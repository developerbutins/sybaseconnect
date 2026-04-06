package com.sybaseconnect.mcp.json;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class JsonParser {
    private final String text;
    private int index;

    private JsonParser(String text) {
        this.text = text;
    }

    public static Object parse(String text) {
        JsonParser parser = new JsonParser(text);
        Object value = parser.parseValue();
        parser.skipWhitespace();
        if (!parser.isAtEnd()) {
            throw new IllegalArgumentException("Unexpected trailing characters in JSON");
        }
        return value;
    }

    private Object parseValue() {
        skipWhitespace();
        if (isAtEnd()) {
            throw new IllegalArgumentException("Unexpected end of JSON input");
        }
        char ch = text.charAt(index);
        if (ch == '{') {
            return parseObject();
        }
        if (ch == '[') {
            return parseArray();
        }
        if (ch == '"') {
            return parseString();
        }
        if (ch == 't' || ch == 'f') {
            return parseBoolean();
        }
        if (ch == 'n') {
            return parseNull();
        }
        if (ch == '-' || Character.isDigit(ch)) {
            return parseNumber();
        }
        throw new IllegalArgumentException("Unexpected character in JSON: " + ch);
    }

    private Map<String, Object> parseObject() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        expect('{');
        skipWhitespace();
        if (peek('}')) {
            expect('}');
            return map;
        }
        while (true) {
            String key = parseString();
            skipWhitespace();
            expect(':');
            Object value = parseValue();
            map.put(key, value);
            skipWhitespace();
            if (peek('}')) {
                expect('}');
                return map;
            }
            expect(',');
        }
    }

    private List<Object> parseArray() {
        List<Object> values = new ArrayList<Object>();
        expect('[');
        skipWhitespace();
        if (peek(']')) {
            expect(']');
            return values;
        }
        while (true) {
            values.add(parseValue());
            skipWhitespace();
            if (peek(']')) {
                expect(']');
                return values;
            }
            expect(',');
        }
    }

    private String parseString() {
        expect('"');
        StringBuilder builder = new StringBuilder();
        while (!isAtEnd()) {
            char ch = text.charAt(index++);
            if (ch == '"') {
                return builder.toString();
            }
            if (ch == '\\') {
                if (isAtEnd()) {
                    throw new IllegalArgumentException("Invalid escape in JSON string");
                }
                char escaped = text.charAt(index++);
                switch (escaped) {
                    case '"': builder.append('"'); break;
                    case '\\': builder.append('\\'); break;
                    case '/': builder.append('/'); break;
                    case 'b': builder.append('\b'); break;
                    case 'f': builder.append('\f'); break;
                    case 'n': builder.append('\n'); break;
                    case 'r': builder.append('\r'); break;
                    case 't': builder.append('\t'); break;
                    case 'u':
                        if (index + 4 > text.length()) {
                            throw new IllegalArgumentException("Invalid unicode escape in JSON string");
                        }
                        builder.append((char) Integer.parseInt(text.substring(index, index + 4), 16));
                        index += 4;
                        break;
                    default:
                        throw new IllegalArgumentException("Unsupported escape in JSON string: " + escaped);
                }
            } else {
                builder.append(ch);
            }
        }
        throw new IllegalArgumentException("Unterminated JSON string");
    }

    private Boolean parseBoolean() {
        if (match("true")) {
            return Boolean.TRUE;
        }
        if (match("false")) {
            return Boolean.FALSE;
        }
        throw new IllegalArgumentException("Invalid boolean value in JSON");
    }

    private Object parseNull() {
        if (match("null")) {
            return null;
        }
        throw new IllegalArgumentException("Invalid null literal in JSON");
    }

    private Number parseNumber() {
        int start = index;
        if (peek('-')) {
            index++;
        }
        while (!isAtEnd() && Character.isDigit(text.charAt(index))) {
            index++;
        }
        if (!isAtEnd() && text.charAt(index) == '.') {
            index++;
            while (!isAtEnd() && Character.isDigit(text.charAt(index))) {
                index++;
            }
        }
        if (!isAtEnd() && (text.charAt(index) == 'e' || text.charAt(index) == 'E')) {
            index++;
            if (!isAtEnd() && (text.charAt(index) == '+' || text.charAt(index) == '-')) {
                index++;
            }
            while (!isAtEnd() && Character.isDigit(text.charAt(index))) {
                index++;
            }
        }
        String raw = text.substring(start, index);
        if (raw.indexOf('.') >= 0 || raw.indexOf('e') >= 0 || raw.indexOf('E') >= 0) {
            return Double.valueOf(raw);
        }
        try {
            return Integer.valueOf(raw);
        } catch (NumberFormatException ignore) {
            return Long.valueOf(raw);
        }
    }

    private void skipWhitespace() {
        while (!isAtEnd()) {
            char ch = text.charAt(index);
            if (ch == ' ' || ch == '\n' || ch == '\r' || ch == '\t') {
                index++;
            } else {
                return;
            }
        }
    }

    private boolean match(String expected) {
        if (text.regionMatches(index, expected, 0, expected.length())) {
            index += expected.length();
            return true;
        }
        return false;
    }

    private boolean peek(char expected) {
        return !isAtEnd() && text.charAt(index) == expected;
    }

    private void expect(char expected) {
        skipWhitespace();
        if (isAtEnd() || text.charAt(index) != expected) {
            throw new IllegalArgumentException("Expected '" + expected + "' in JSON");
        }
        index++;
    }

    private boolean isAtEnd() {
        return index >= text.length();
    }
}
