package devflow;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * analyze 命令实现：业务需求文本 → 五份设计文档
 * （功能清单 / DFD(Mermaid) / 用例图(PlantUML) / 类图(PlantUML) / 建表 DDL）
 */
public class Analyzer {

    public void run(String reqFile, String outDirName) throws IOException {
        Path reqPath = Paths.get(reqFile);
        if (!Files.exists(reqPath)) {
            throw new IOException("需求文件不存在: " + reqFile);
        }
        Path promptFile = Paths.get("prompt", "analyze-system.txt");
        if (!Files.exists(promptFile)) {
            throw new IOException("未找到提示词文件 prompt/analyze-system.txt，请在 DevFlow 项目目录下运行");
        }
        String key = System.getenv("ZHIPU_API_KEY");
        if (key == null || key.isBlank()) {
            throw new IOException("未设置环境变量 ZHIPU_API_KEY");
        }

        String requirement = Files.readString(reqPath, StandardCharsets.UTF_8);
        String systemPrompt = Files.readString(promptFile, StandardCharsets.UTF_8);

        String base = (outDirName != null && !outDirName.isBlank())
                ? outDirName
                : reqPath.getFileName().toString().replaceAll("\\.[^.]+$", "");
        Path outDir = Paths.get("output", base);
        Files.createDirectories(outDir);

        System.out.println("正在调用 GLM 分析需求并生成设计文档，请稍候（通常 10~30 秒）...");
        LlmClient client = new LlmClient(key);
        String result = client.chat(systemPrompt, "请分析以下业务需求：\n\n" + requirement);

        int generated = 0;
        generated += save(outDir, result, "FEATURES", "功能清单.md");
        String dfd = extract(result, "DFD");
        if (dfd != null) {
            writeFile(outDir, "dfd.mmd", dfd);
            generatePreview(outDir, dfd);
            generated++;
        } else {
            System.out.println("[警告] 模型输出中未找到分节 <<<DFD>>>，跳过 dfd.mmd");
        }
        generated += save(outDir, result, "USECASE", "usecase.puml");
        generated += save(outDir, result, "CLASS", "class.puml");
        generated += save(outDir, result, "SQL", "schema.sql");

        System.out.println("[OK] 共生成 " + generated + "/5 个文件（另含 DFD 预览页 preview.html），输出目录: " + outDir.toAbsolutePath());
    }

    /** 提取 <<<NAME>>> ... <<<END>>> 分节内容；不存在返回 null */
    private static String extract(String all, String tag) {
        String open = "<<<" + tag + ">>>";
        int start = all.indexOf(open);
        if (start < 0) {
            return null;
        }
        start += open.length();
        int end = all.indexOf("<<<END>>>", start);
        String content = (end > start ? all.substring(start, end) : all.substring(start));
        return cleanFence(content);
    }

    /**
     * 提取分节并写入文件
     * @return 1=成功，0=该节缺失
     */
    private static int save(Path outDir, String all, String tag, String fileName) throws IOException {
        String content = extract(all, tag);
        if (content == null) {
            System.out.println("[警告] 模型输出中未找到分节 <<<" + tag + ">>>，跳过 " + fileName);
            return 0;
        }
        writeFile(outDir, fileName, content);
        System.out.println("  已生成: " + outDir.resolve(fileName) + " (" + content.length() + " 字符)");
        return 1;
    }

    private static void writeFile(Path outDir, String fileName, String content) throws IOException {
        Path target = outDir.resolve(fileName);
        Files.writeString(target, content + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    /** 生成 DFD 本地预览页（内嵌 mermaid 源码 + 本地渲染库，无需联网） */
    private static void generatePreview(Path outDir, String dfd) throws IOException {
        String esc = dfd.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        String html = "<!DOCTYPE html>\n"
                + "<html lang=\"zh\">\n<head>\n<meta charset=\"UTF-8\">\n"
                + "<title>DevFlow - DFD 本地预览</title>\n"
                + "<script src=\"../../lib/mermaid.min.js\"></script>\n"
                + "<style>body{font-family:'Microsoft YaHei',sans-serif;margin:24px;}</style>\n"
                + "</head>\n<body>\n"
                + "<h2>DevFlow · DFD 本地预览（Mermaid）</h2>\n"
                + "<pre class=\"mermaid\">\n" + esc + "\n</pre>\n"
                + "<script>mermaid.initialize({ startOnLoad: true, theme: 'default' });</script>\n"
                + "</body>\n</html>\n";
        Files.writeString(outDir.resolve("preview.html"), html, StandardCharsets.UTF_8);
        System.out.println("  已生成: " + outDir.resolve("preview.html") + " (双击即可在浏览器查看 DFD)");
    }

    /** 容错：去掉模型可能多加的 Markdown 代码围栏 */
    private static String cleanFence(String s) {
        String t = s.trim();
        if (t.startsWith("```")) {
            int firstNewLine = t.indexOf('\n');
            if (firstNewLine > 0) {
                t = t.substring(firstNewLine + 1);
            }
            int lastFence = t.lastIndexOf("```");
            if (lastFence >= 0) {
                t = t.substring(0, lastFence);
            }
            t = t.trim();
        }
        return t;
    }
}
