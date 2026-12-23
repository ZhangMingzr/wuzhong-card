import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 压测用极简扁平 JSON 读取器（只够本工具的报文用） */
public final class Json {
    private Json() {}

    public static String str(String json, String key) {
        if (json == null) return "";
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json);
        return m.find() ? m.group(1).replace("\\\"", "\"").replace("\\\\", "\\") : "";
    }

    public static int num(String json, String key, int def) {
        if (json == null) return def;
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+)").matcher(json);
        return m.find() ? Integer.parseInt(m.group(1)) : def;
    }

    /** 取出某个数组字段的内部文本（不含外层 []） */
    public static String array(String json, String key) {
        if (json == null) return "";
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\\[(.*?)\\]").matcher(json);
        return m.find() ? m.group(1) : "";
    }

    /** 数组里条目个数（按 "s": 出现次数粗算） */
    public static int arrayCount(String innerArray) {
        if (innerArray == null || innerArray.isEmpty()) return 0;
        int n = 0;
        Matcher m = Pattern.compile("\"s\"\\s*:").matcher(innerArray);
        while (m.find()) n++;
        return n;
    }
}
