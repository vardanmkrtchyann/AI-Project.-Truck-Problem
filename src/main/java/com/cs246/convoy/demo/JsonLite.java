package com.cs246.convoy.demo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Tiny JSON reader for config/maps (objects, arrays, strings, numbers, booleans, null). */
final class JsonLite {

    private JsonLite() { }

    @SuppressWarnings("unchecked")
    static Map<String, Object> obj(Object o) { return (Map<String, Object>) o; }

    @SuppressWarnings("unchecked")
    static List<Object> arr(Object o) { return (List<Object>) o; }

    static String str(Object o, String def) {
        return o == null ? def : String.valueOf(o);
    }

    static int numInt(Object o, int def) {
        if (o instanceof Number n) return n.intValue();
        if (o == null) return def;
        try { return (int) Double.parseDouble(String.valueOf(o)); }
        catch (Exception e) { return def; }
    }

    static double numDouble(Object o, double def) {
        if (o instanceof Number n) return n.doubleValue();
        if (o == null) return def;
        try { return Double.parseDouble(String.valueOf(o)); }
        catch (Exception e) { return def; }
    }

    static boolean bool(Object o, boolean def) {
        if (o instanceof Boolean b) return b;
        return def;
    }

    static Object parse(String text) {
        return new Parser(text).parseValue();
    }

    private static final class Parser {
        private final String s;
        private int i;

        Parser(String s) { this.s = s; }

        Object parseValue() {
            skip();
            if (i >= s.length()) throw new IllegalArgumentException("unexpected end");
            char c = s.charAt(i);
            if (c == '{') return parseObject();
            if (c == '[') return parseArray();
            if (c == '"') return parseString();
            if (c == 't' || c == 'f') return parseBool();
            if (c == 'n') return parseNull();
            return parseNumber();
        }

        Map<String, Object> parseObject() {
            expect('{');
            Map<String, Object> m = new LinkedHashMap<>();
            skip();
            if (peek('}')) { i++; return m; }
            while (true) {
                skip();
                String key = parseString();
                skip();
                expect(':');
                Object val = parseValue();
                m.put(key, val);
                skip();
                if (peek('}')) { i++; return m; }
                expect(',');
            }
        }

        List<Object> parseArray() {
            expect('[');
            List<Object> a = new ArrayList<>();
            skip();
            if (peek(']')) { i++; return a; }
            while (true) {
                a.add(parseValue());
                skip();
                if (peek(']')) { i++; return a; }
                expect(',');
            }
        }

        String parseString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\\' && i < s.length()) {
                    char e = s.charAt(i++);
                    sb.append(switch (e) {
                        case '"', '\\', '/' -> e;
                        case 'n' -> '\n';
                        case 't' -> '\t';
                        case 'r' -> '\r';
                        default -> e;
                    });
                } else sb.append(c);
            }
            throw new IllegalArgumentException("unterminated string");
        }

        Object parseNumber() {
            int start = i;
            if (peek('-')) i++;
            while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
            String n = s.substring(start, i);
            if (n.contains(".")) return Double.parseDouble(n);
            return Long.parseLong(n);
        }

        Boolean parseBool() {
            if (s.startsWith("true", i)) { i += 4; return true; }
            if (s.startsWith("false", i)) { i += 5; return false; }
            throw new IllegalArgumentException("bad bool at " + i);
        }

        Object parseNull() {
            if (s.startsWith("null", i)) { i += 4; return null; }
            throw new IllegalArgumentException("bad null at " + i);
        }

        void skip() {
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == '/' && i + 1 < s.length() && s.charAt(i + 1) == '/') {
                    i += 2;
                    while (i < s.length() && s.charAt(i) != '\n') i++;
                    continue;
                }
                if (!Character.isWhitespace(c)) break;
                i++;
            }
        }

        boolean peek(char c) { return i < s.length() && s.charAt(i) == c; }

        void expect(char c) {
            skip();
            if (!peek(c)) throw new IllegalArgumentException("expected '" + c + "' at " + i);
            i++;
        }
    }
}
