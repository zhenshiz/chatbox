package com.zhenshiz.chatbox.utils.chatbox;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class JsonArrayMerge {
    private static final Set<String> keysToMerge = Set.of("condition", "value", "command", "unlockCommand");

    public static String process(String s) {
        StringBuilder out = new StringBuilder(s.length());
        outputValue(s, skipWs(s, 0), out, 0);
        return out.toString();
    }

    /* ---------- 输出值，返回结束位置（不含） ---------- */
    private static int outputValue(String s, int start, StringBuilder out, int level) {
        int i = skipWs(s, start);
        char c = s.charAt(i);
        if (c == '{') return outputObject(s, i, out, level);
        if (c == '[') return outputArray(s, i, out, level);
        if (c == '"') {
            int end = scanString(s, i);
            out.append(s, i, end);
            return end;
        }
        int end = i;
        while (end < s.length() && !isDelimiter(s.charAt(end))) end++;
        out.append(s, i, end);
        return end;
    }

    /* ---------- 对象：先扫描成员位置，再按规则输出 ---------- */
    private static int outputObject(String s, int start, StringBuilder out, int level) {
        List<Member> members = new ArrayList<>();
        int i = skipWs(s, start + 1);
        if (s.charAt(i) == '}') { out.append("{}"); return i + 1; }
        while (true) {
            i = skipWs(s, i);
            int ks = i, ke = scanString(s, i);
            String key = decodeString(s, ks, ke);
            i = skipWs(s, ke);
            i++;                                   // ':'
            i = skipWs(s, i);
            int vs = i, ve = scanValue(s, i);
            members.add(new Member(key, vs, ve));
            i = skipWs(s, ve);
            char c = s.charAt(i);
            if (c == ',') { i++; continue; }
            if (c == '}') { i++; break; }
            throw new IllegalArgumentException("JSON 错误");
        }

        boolean mvel = false;
        for (Member m : members) {
            if ("type".equals(m.key) && s.charAt(m.vs) == '"') {
                mvel = "MVEL".equalsIgnoreCase(decodeString(s, m.vs, m.ve));
                break;
            }
        }

        out.append("{\n");
        for (int k = 0; k < members.size(); k++) {
            Member m = members.get(k);
            indent(out, level + 1);
            writeString(out, m.key);
            out.append(": ");

            boolean merged = false;
            if ((keysToMerge.contains(m.key)) && s.charAt(m.vs) == '[' && isStringArray(s, m.vs)) {
                boolean addSemi = "command".equals(m.key) || "value".equals(m.key) && !mvel;
                mergeStringArray(s, m.vs, out, addSemi);
                merged = true;
            }
            if (!merged) outputValue(s, m.vs, out, level + 1);

            if (k < members.size() - 1) out.append(',');
            out.append('\n');
        }
        indent(out, level);
        out.append('}');
        return i;
    }

    /* ---------- 普通数组：递归输出，元素内可能含嵌套目标键 ---------- */
    private static int outputArray(String s, int start, StringBuilder out, int level) {
        int i = skipWs(s, start + 1);
        if (s.charAt(i) == ']') { out.append("[]"); return i + 1; }
        out.append("[\n");
        while (true) {
            i = skipWs(s, i);
            indent(out, level + 1);
            i = outputValue(s, i, out, level + 1);
            i = skipWs(s, i);
            char c = s.charAt(i);
            if (c == ',') { i++; out.append(",\n"); continue; }
            if (c == ']') { i++; break; }
            throw new IllegalArgumentException("JSON 错误");
        }
        out.append('\n');
        indent(out, level);
        out.append(']');
        return i;
    }

    private record Member(String key, int vs, int ve) { }

    private static boolean isStringArray(String s, int vs) {
        int i = skipWs(s, vs + 1);
        if (s.charAt(i) == ']') return true;              // 空数组视为字符串数组
        while (true) {
            i = skipWs(s, i);
            if (s.charAt(i) != '"') return false;
            i = skipWs(s, scanString(s, i));
            char c = s.charAt(i);
            if (c == ',') { i++; continue; }
            return c == ']';
        }
    }

    private static void mergeStringArray(String s, int vs, StringBuilder out, boolean addSemi) {
        List<String> items = new ArrayList<>();
        int i = skipWs(s, vs + 1);
        if (s.charAt(i) == ']') { out.append("\"\""); return; }
        while (true) {
            i = skipWs(s, i);
            int end = scanString(s, i);
            items.add(decodeString(s, i, end));
            i = skipWs(s, end);
            char c = s.charAt(i);
            if (c == ',') { i++; continue; }
            if (c == ']') break;
            throw new IllegalArgumentException("JSON 错误");
        }
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < items.size(); k++) {
            String str = items.get(k);
            if (addSemi && k < items.size() - 1 && !str.endsWith(";")) str = str + ";";
            sb.append(str);
        }
        writeString(out, sb.toString());
    }

    /** start 指向 '"'，返回匹配结束引号之后的位置 */
    private static int scanString(String s, int start) {
        int i = start + 1;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '\\') { i += 2; continue; }
            if (c == '"') return i + 1;
            i++;
        }
        throw new IllegalArgumentException("字符串未结束");
    }

    /** start 指向 '"'，end 为结束引号之后 */
    private static String decodeString(String s, int start, int end) {
        StringBuilder sb = new StringBuilder(end - start - 2);
        int i = start + 1, last = end - 1;
        while (i < last) {
            char c = s.charAt(i++);
            if (c != '\\') { sb.append(c); continue; }
            char e = s.charAt(i++);
            switch (e) {
                case '"': sb.append('"'); break;
                case '\\': sb.append('\\'); break;
                case '/': sb.append('/'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'u':
                    sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                    i += 4; break;
                default: throw new IllegalArgumentException("非法转义");
            }
        }
        return sb.toString();
    }

    /** 只扫描不处理，返回值的结束位置（不含） */
    private static int scanValue(String s, int start) {
        int i = start;
        char c = s.charAt(i);
        if (c == '"') return scanString(s, i);
        if (c == '{' || c == '[') {
            int depth = 0;
            while (i < s.length()) {
                char ch = s.charAt(i);
                if (ch == '"') { i = scanString(s, i); continue; }
                if (ch == '{' || ch == '[') depth++;
                else if (ch == '}' || ch == ']') { if (--depth == 0) return i + 1; }
                i++;
            }
            throw new IllegalArgumentException("括号未匹配");
        }
        while (i < s.length() && !isDelimiter(s.charAt(i))) i++;
        return i;
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private static boolean isDelimiter(char c) {return c == ',' || c == '}' || c == ']' || Character.isWhitespace(c);}

    private static int skipWs(String s, int i) {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        return i;
    }

    private static void indent(StringBuilder sb, int level) {
        sb.append("  ".repeat(Math.max(0, level)));
    }

    private static void writeString(StringBuilder sb, String str) {
        sb.append('"');
        for (int k = 0; k < str.length(); k++) {
            char c = str.charAt(k);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        sb.append('"');
    }
}