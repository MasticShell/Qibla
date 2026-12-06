/*
 * This file is part of Qibla, a fork of Compass.
 * Copyright (C) 2026 MasticShell
 * Based on Compass, Copyright (C) 2021-2026 Philipp Bobek <philipp.bobek@mailbox.org>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Qibla is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.Deflater;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reproducible offline data generator for Qibla (JDK 21+, zero external dependencies).
 *
 * <p>Usage:
 * <pre>
 *   java tools/GeoDataGenerator.java \
 *     &lt;cities500.zip&gt; \
 *     &lt;admin1CodesASCII.txt&gt; \
 *     &lt;ne_50m_admin_0_countries.geojson&gt; \
 *     &lt;output-assets-dir&gt;
 * </pre>
 *
 * <p>Outputs:
 * <ul>
 *   <li>{@code cities_core.qbin} (gzip-compressed, magic {@code QBLC}, version 1)</li>
 *   <li>{@code cities_aliases.qbin} (gzip-compressed, magic {@code QBLA}, version 1)</li>
 *   <li>{@code world_map_50m.qbin} (gzip-compressed, magic {@code QBLM}, version 1)</li>
 * </ul>
 */
public final class GeoDataGenerator {

    private static final int FORMAT_VERSION = 1;
    private static final int NONE_U16 = 0xFFFF;
    private static final Pattern NUMERIC_ONLY = Pattern.compile("^[0-9\\s\\-+.]+$");
    private static final Pattern IATA_CODE = Pattern.compile("^[A-Z]{3}$");

    private record CityRow(
        String name,
        int latE4,
        int lonE4,
        int countryIdx,
        int admin1Idx,
        int population,
        byte[] aliasesUtf8
    ) {}

    public static void main(String[] args) throws Exception {
        if (args.length != 4) {
            System.err.println("Usage: java GeoDataGenerator.java <cities500.zip> <admin1CodesASCII.txt> <ne_50m.geojson> <outDir>");
            System.exit(1);
        }
        Path citiesZip = Path.of(args[0]);
        Path admin1Txt = Path.of(args[1]);
        Path geoJson = Path.of(args[2]);
        Path outDir = Path.of(args[3]);
        Files.createDirectories(outDir);

        System.out.println("=== Input SHA-256 ===");
        System.out.println(citiesZip.getFileName() + ": " + sha256(citiesZip));
        System.out.println(admin1Txt.getFileName() + ": " + sha256(admin1Txt));
        System.out.println(geoJson.getFileName() + ": " + sha256(geoJson));

        Map<String, String> admin1Map = loadAdmin1(admin1Txt);
        System.out.printf(Locale.US, "Loaded %,d admin1 regions%n", admin1Map.size());

        buildCities(citiesZip, admin1Map, outDir.resolve("cities_core.qbin"), outDir.resolve("cities_aliases.qbin"));
        buildWorldMap(geoJson, outDir.resolve("world_map_50m.qbin"));

        System.out.println("=== Output SHA-256 ===");
        for (String name : List.of("cities_core.qbin", "cities_aliases.qbin", "world_map_50m.qbin")) {
            Path p = outDir.resolve(name);
            System.out.printf(Locale.US, "%s: %,d bytes (%.2f MB) sha256=%s%n",
                name, Files.size(p), Files.size(p) / 1048576.0, sha256(p));
        }
    }

    /** Must stay strictly identical to com.masticshell.android.qibla.util.TextNormalizer.normalize. */
    static String normalize(String input) {
        if (input == null || input.isEmpty()) return "";
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(decomposed.length());
        boolean lastWasSpace = true;

        int i = 0;
        while (i < decomposed.length()) {
            int cp = decomposed.codePointAt(i);
            i += Character.charCount(cp);

            if (isStrippedMark(cp) || cp == 0x0640) {
                continue;
            }

            switch (cp) {
                // Arabic / Persian / Urdu / Pashto unification
                case 0x0622, 0x0623, 0x0625, 0x0671 -> { sb.append('\u0627'); lastWasSpace = false; continue; }
                case 0x0649, 0x06CC, 0x06D0, 0x06D2, 0x0626 -> { sb.append('\u064A'); lastWasSpace = false; continue; }
                case 0x0629, 0x06C0, 0x06D5 -> { sb.append('\u0647'); lastWasSpace = false; continue; }
                case 0x06A9 -> { sb.append('\u0643'); lastWasSpace = false; continue; }
                case 0x0624 -> { sb.append('\u0648'); lastWasSpace = false; continue; }
                case 0x06BA -> { sb.append('\u0646'); lastWasSpace = false; continue; }
                // Special Latin letters
                case 0x00DF, 0x1E9E -> { sb.append("ss"); lastWasSpace = false; continue; }
                case 0x00D8, 0x00F8 -> { sb.append('o'); lastWasSpace = false; continue; }
                case 0x0141, 0x0142 -> { sb.append('l'); lastWasSpace = false; continue; }
                case 0x0110, 0x0111, 0x00D0, 0x00F0 -> { sb.append('d'); lastWasSpace = false; continue; }
                case 0x00DE, 0x00FE -> { sb.append("th"); lastWasSpace = false; continue; }
                case 0x0152, 0x0153 -> { sb.append("oe"); lastWasSpace = false; continue; }
                case 0x00C6, 0x00E6 -> { sb.append("ae"); lastWasSpace = false; continue; }
                case 0x0131 -> { sb.append('i'); lastWasSpace = false; continue; }
                case 0x02BB, 0x02BC -> { continue; }
                default -> {}
            }

            if (isSeparator(cp)) {
                if (!lastWasSpace) {
                    sb.append(' ');
                    lastWasSpace = true;
                }
            } else {
                int lower = Character.toLowerCase(cp);
                sb.appendCodePoint(lower);
                lastWasSpace = false;
            }
        }

        int len = sb.length();
        if (len > 0 && sb.charAt(len - 1) == ' ') {
            sb.setLength(len - 1);
        }
        return Normalizer.normalize(sb.toString(), Normalizer.Form.NFC);
    }

    private static boolean isStrippedMark(int cp) {
        return (cp >= 0x0300 && cp <= 0x036F)
            || (cp >= 0x1AB0 && cp <= 0x1AFF)
            || (cp >= 0x1DC0 && cp <= 0x1DFF)
            || (cp >= 0xFE20 && cp <= 0xFE2F)
            || (cp >= 0x0483 && cp <= 0x0489)
            || (cp >= 0x2DE0 && cp <= 0x2DFF)
            || (cp >= 0xA66F && cp <= 0xA67D)
            || (cp >= 0x0610 && cp <= 0x061A)
            || (cp >= 0x064B && cp <= 0x065F)
            || cp == 0x0670
            || (cp >= 0x06D6 && cp <= 0x06ED);
    }

    private static boolean isSeparator(int cp) {
        return Character.isWhitespace(cp)
            || cp == '-' || cp == 0x2013 || cp == 0x2014
            || cp == '\'' || cp == 0x2019 || cp == 0x2018 || cp == '`'
            || cp == '.' || cp == ',' || cp == '/' || cp == '\\'
            || cp == '(' || cp == ')' || cp == '[' || cp == ']'
            || cp == '_' || cp == ':' || cp == ';';
    }

    private static Map<String, String> loadAdmin1(Path admin1Txt) throws IOException {
        Map<String, String> map = new HashMap<>();
        try (BufferedReader br = Files.newBufferedReader(admin1Txt, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isEmpty()) continue;
                String[] parts = line.split("\t", -1);
                if (parts.length >= 2) {
                    String code = parts[0].trim();
                    String name = parts[1].trim();
                    if (!code.isEmpty() && !name.isEmpty()) {
                        map.put(code, name);
                    }
                }
            }
        }
        return map;
    }

    private static void buildCities(Path citiesZip, Map<String, String> admin1Lookup, Path coreOut, Path aliasOut) throws IOException {
        List<String> countries = new ArrayList<>();
        Map<String, Integer> countryToIdx = new HashMap<>();
        List<String> admin1Names = new ArrayList<>();
        Map<String, Integer> admin1ToIdx = new HashMap<>();
        List<CityRow> rows = new ArrayList<>(250_000);

        long totalAliases = 0;
        int maxAliasBytes = 0;
        int maxNameBytes = 0;

        try (ZipFile zf = new ZipFile(citiesZip.toFile())) {
            ZipEntry entry = zf.entries().nextElement();
            try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new BufferedInputStream(zf.getInputStream(entry), 1 << 16), StandardCharsets.UTF_8), 1 << 16)) {
                String line;
                LinkedHashSet<String> seen = new LinkedHashSet<>();
                List<String> extra = new ArrayList<>();
                while ((line = br.readLine()) != null) {
                    String[] p = line.split("\t", -1);
                    if (p.length < 15) continue;
                    String name = p[1].trim();
                    if (name.isEmpty()) continue;
                    String ascii = p[2].trim();
                    String alts = p[3];
                    double lat = Double.parseDouble(p[4]);
                    double lon = Double.parseDouble(p[5]);
                    int latE4 = (int) Math.round(lat * 10_000.0);
                    int lonE4 = (int) Math.round(lon * 10_000.0);
                    String cc = p[8].trim().toUpperCase(Locale.ROOT);
                    String admin1Code = p[10].trim();
                    int pop = p[14].isEmpty() ? 0 : (int) Math.min(Integer.MAX_VALUE, Long.parseLong(p[14]));

                    int cIdx = NONE_U16;
                    if (cc.length() == 2) {
                        cIdx = countryToIdx.computeIfAbsent(cc, k -> {
                            countries.add(k);
                            return countries.size() - 1;
                        });
                    }
                    int aIdx = NONE_U16;
                    if (!cc.isEmpty() && !admin1Code.isEmpty()) {
                        String regionName = admin1Lookup.get(cc + "." + admin1Code);
                        if (regionName != null && !regionName.equalsIgnoreCase(name)) {
                            aIdx = admin1ToIdx.computeIfAbsent(regionName, k -> {
                                admin1Names.add(k);
                                return admin1Names.size() - 1;
                            });
                        }
                    }

                    seen.clear();
                    extra.clear();
                    String normName = normalize(name);
                    if (!normName.isEmpty()) seen.add(normName);

                    String normAscii = normalize(ascii);
                    if (!normAscii.isEmpty() && seen.add(normAscii)) {
                        extra.add(normAscii);
                    }
                    if (!alts.isEmpty()) {
                        String[] arr = alts.split(",");
                        for (String raw : arr) {
                            String a = raw.trim();
                            if (a.isEmpty()) continue;
                            if (a.startsWith("http://") || a.startsWith("https://")) continue;
                            if (NUMERIC_ONLY.matcher(a).matches()) continue;
                            if (IATA_CODE.matcher(a).matches()) continue;
                            String na = normalize(a);
                            if (na.length() < 2) continue;
                            if (seen.add(na)) {
                                extra.add(na);
                            }
                        }
                    }
                    totalAliases += extra.size();
                    byte[] aliasBytes = extra.isEmpty()
                        ? new byte[0]
                        : String.join("\0", extra).getBytes(StandardCharsets.UTF_8);
                    if (aliasBytes.length > maxAliasBytes) maxAliasBytes = aliasBytes.length;

                    byte[] nameBytes = truncateUtf8(name, 255);
                    if (nameBytes.length > maxNameBytes) maxNameBytes = nameBytes.length;

                    rows.add(new CityRow(new String(nameBytes, StandardCharsets.UTF_8), latE4, lonE4, cIdx, aIdx, pop, aliasBytes));
                }
            }
        }

        if (countries.size() >= NONE_U16) throw new IllegalStateException("Too many countries: " + countries.size());
        if (admin1Names.size() >= NONE_U16) throw new IllegalStateException("Too many admin1 regions: " + admin1Names.size());

        // Sort strictly by population descending, then name ascending for deterministic output
        rows.sort(Comparator.comparingInt(CityRow::population).reversed().thenComparing(CityRow::name));

        try (DataOutputStream core = openGzip(coreOut);
             DataOutputStream alias = openGzip(aliasOut)) {
            core.writeBytes("QBLC");
            core.writeByte(FORMAT_VERSION);
            core.writeInt(rows.size());
            core.writeShort(countries.size());
            for (String cc : countries) {
                core.writeByte(cc.charAt(0));
                core.writeByte(cc.charAt(1));
            }
            core.writeShort(admin1Names.size());
            for (String a : admin1Names) {
                byte[] ab = truncateUtf8(a, 255);
                core.writeByte(ab.length);
                core.write(ab);
            }

            alias.writeBytes("QBLA");
            alias.writeByte(FORMAT_VERSION);
            alias.writeInt(rows.size());

            for (CityRow r : rows) {
                writeS24(core, r.latE4());
                writeS24(core, r.lonE4());
                core.writeShort(r.countryIdx());
                core.writeShort(r.admin1Idx());
                core.writeInt(r.population());
                byte[] nb = r.name().getBytes(StandardCharsets.UTF_8);
                core.writeByte(nb.length);
                core.write(nb);

                writeUVarInt(alias, r.aliasesUtf8().length);
                if (r.aliasesUtf8().length > 0) {
                    alias.write(r.aliasesUtf8());
                }
            }
        }

        System.out.printf(Locale.US,
            "Built cities: %,d rows | %d countries | %,d admin1 | %,d dedup aliases | maxName=%dB maxAlias=%dB%n",
            rows.size(), countries.size(), admin1Names.size(), totalAliases, maxNameBytes, maxAliasBytes);
    }

    private static void buildWorldMap(Path geoJsonPath, Path mapOut) throws IOException {
        String text = Files.readString(geoJsonPath, StandardCharsets.UTF_8);
        JsonParser parser = new JsonParser(text);
        @SuppressWarnings("unchecked")
        Map<String, Object> root = (Map<String, Object>) parser.parseValue();
        @SuppressWarnings("unchecked")
        List<Object> features = (List<Object>) root.get("features");

        List<int[]> rings = new ArrayList<>();
        long totalVertices = 0;

        for (Object fObj : features) {
            @SuppressWarnings("unchecked")
            Map<String, Object> feature = (Map<String, Object>) fObj;
            @SuppressWarnings("unchecked")
            Map<String, Object> geom = (Map<String, Object>) feature.get("geometry");
            if (geom == null) continue;
            String type = (String) geom.get("type");
            @SuppressWarnings("unchecked")
            List<Object> coords = (List<Object>) geom.get("coordinates");
            if ("Polygon".equals(type) && !coords.isEmpty()) {
                addExteriorRing(coords.get(0), rings);
            } else if ("MultiPolygon".equals(type)) {
                for (Object polyObj : coords) {
                    @SuppressWarnings("unchecked")
                    List<Object> poly = (List<Object>) polyObj;
                    if (!poly.isEmpty()) {
                        addExteriorRing(poly.get(0), rings);
                    }
                }
            }
        }

        try (DataOutputStream out = openGzip(mapOut)) {
            out.writeBytes("QBLM");
            out.writeByte(FORMAT_VERSION);
            out.writeInt(rings.size());
            ByteArrayOutputStream buf = new ByteArrayOutputStream(4096);
            for (int[] xy : rings) {
                int vCount = xy.length / 2;
                totalVertices += vCount;
                int minLon = Integer.MAX_VALUE, minLat = Integer.MAX_VALUE;
                int maxLon = Integer.MIN_VALUE, maxLat = Integer.MIN_VALUE;
                for (int i = 0; i < xy.length; i += 2) {
                    int lon = xy[i], lat = xy[i + 1];
                    if (lon < minLon) minLon = lon;
                    if (lon > maxLon) maxLon = lon;
                    if (lat < minLat) minLat = lat;
                    if (lat > maxLat) maxLat = lat;
                }
                out.writeInt(minLon);
                out.writeInt(minLat);
                out.writeInt(maxLon);
                out.writeInt(maxLat);
                out.writeInt(vCount);
                int prevLon = xy[0], prevLat = xy[1];
                out.writeInt(prevLon);
                out.writeInt(prevLat);
                buf.reset();
                for (int i = 2; i < xy.length; i += 2) {
                    writeSVarInt(buf, xy[i] - prevLon);
                    writeSVarInt(buf, xy[i + 1] - prevLat);
                    prevLon = xy[i];
                    prevLat = xy[i + 1];
                }
                out.write(buf.toByteArray());
            }
        }

        System.out.printf(Locale.US, "Built world map: %,d exterior rings | %,d quantized vertices%n", rings.size(), totalVertices);
    }

    @SuppressWarnings("unchecked")
    private static void addExteriorRing(Object ringObj, List<int[]> out) {
        List<Object> pts = (List<Object>) ringObj;
        int[] tmp = new int[pts.size() * 2];
        int n = 0;
        int lastLon = Integer.MIN_VALUE, lastLat = Integer.MIN_VALUE;
        for (Object pObj : pts) {
            List<Object> p = (List<Object>) pObj;
            int lon = (int) Math.round(((Number) p.get(0)).doubleValue() * 1_000.0);
            int lat = (int) Math.round(((Number) p.get(1)).doubleValue() * 1_000.0);
            if (lon == lastLon && lat == lastLat) continue;
            tmp[n++] = lon;
            tmp[n++] = lat;
            lastLon = lon;
            lastLat = lat;
        }
        // Drop closing duplicate vertex (renderer closes path explicitly)
        if (n >= 4 && tmp[0] == tmp[n - 2] && tmp[1] == tmp[n - 1]) {
            n -= 2;
        }
        if (n >= 6) {
            int[] exact = new int[n];
            System.arraycopy(tmp, 0, exact, 0, n);
            out.add(exact);
        }
    }

    private static DataOutputStream openGzip(Path out) throws IOException {
        GZIPOutputStream gz = new GZIPOutputStream(new BufferedOutputStream(Files.newOutputStream(out), 1 << 16)) {
            { def.setLevel(Deflater.BEST_COMPRESSION); }
        };
        return new DataOutputStream(new BufferedOutputStream(gz, 1 << 16));
    }

    private static void writeS24(DataOutputStream out, int v) throws IOException {
        if (v < -8_388_608 || v > 8_388_607) throw new IllegalArgumentException("s24 overflow: " + v);
        out.writeByte((v >> 16) & 0xFF);
        out.writeByte((v >> 8) & 0xFF);
        out.writeByte(v & 0xFF);
    }

    private static void writeUVarInt(DataOutputStream out, int v) throws IOException {
        int u = v;
        while ((u & ~0x7F) != 0) {
            out.writeByte((u & 0x7F) | 0x80);
            u >>>= 7;
        }
        out.writeByte(u);
    }

    private static void writeSVarInt(ByteArrayOutputStream out, int v) {
        int u = (v << 1) ^ (v >> 31);
        while ((u & ~0x7F) != 0) {
            out.write((u & 0x7F) | 0x80);
            u >>>= 7;
        }
        out.write(u);
    }

    private static byte[] truncateUtf8(String s, int maxBytes) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        if (b.length <= maxBytes) return b;
        int end = maxBytes;
        while (end > 0 && (b[end] & 0xC0) == 0x80) end--;
        byte[] trimmed = new byte[end];
        System.arraycopy(b, 0, trimmed, 0, end);
        return trimmed;
    }

    private static String sha256(Path path) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (var in = Files.newInputStream(path)) {
            byte[] buf = new byte[1 << 16];
            int r;
            while ((r = in.read(buf)) != -1) md.update(buf, 0, r);
        }
        StringBuilder sb = new StringBuilder(64);
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    /** Minimal zero-dependency RFC 8259 JSON parser for GeoJSON. */
    private static final class JsonParser {
        private final String s;
        private int pos;

        JsonParser(String s) { this.s = s; }

        Object parseValue() {
            skipWs();
            char c = s.charAt(pos);
            return switch (c) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> parseString();
                case 't' -> { pos += 4; yield Boolean.TRUE; }
                case 'f' -> { pos += 5; yield Boolean.FALSE; }
                case 'n' -> { pos += 4; yield null; }
                default -> parseNumber();
            };
        }

        private Map<String, Object> parseObject() {
            pos++; // '{'
            Map<String, Object> map = new HashMap<>();
            skipWs();
            if (s.charAt(pos) == '}') { pos++; return map; }
            while (true) {
                skipWs();
                String key = parseString();
                skipWs();
                if (s.charAt(pos++) != ':') throw new IllegalStateException("Expected ':' at " + pos);
                Object val = parseValue();
                map.put(key, val);
                skipWs();
                char next = s.charAt(pos++);
                if (next == '}') return map;
                if (next != ',') throw new IllegalStateException("Expected ',' or '}' at " + pos);
            }
        }

        private List<Object> parseArray() {
            pos++; // '['
            List<Object> list = new ArrayList<>();
            skipWs();
            if (s.charAt(pos) == ']') { pos++; return list; }
            while (true) {
                list.add(parseValue());
                skipWs();
                char next = s.charAt(pos++);
                if (next == ']') return list;
                if (next != ',') throw new IllegalStateException("Expected ',' or ']' at " + pos);
            }
        }

        private String parseString() {
            pos++; // '"'
            StringBuilder sb = new StringBuilder();
            while (true) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    char e = s.charAt(pos++);
                    switch (e) {
                        case '"', '\\', '/' -> sb.append(e);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                            pos += 4;
                        }
                        default -> sb.append(e);
                    }
                } else {
                    sb.append(c);
                }
            }
        }

        private Number parseNumber() {
            int start = pos;
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') pos++;
                else break;
            }
            return Double.parseDouble(s.substring(start, pos));
        }

        private void skipWs() {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++;
                else break;
            }
        }
    }
}
