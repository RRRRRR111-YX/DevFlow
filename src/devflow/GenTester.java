package devflow;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * gentest 命令实现：Java 类 → AI 生成 JUnit4 测试 → 本地编译运行 →
 * 失败信息回喂 AI 修复 → 循环直至全部通过（或用尽轮次）。
 *
 * 闭环流程对应教材实验7-1 的"运行测试 → 分析结果 → 修复错误 → 回归验证"，
 * 将人工流程自动化为 Agent 循环。
 */
public class GenTester {

    /** 生成后最多允许的修复轮数 */
    private static final int MAX_FIX_ROUNDS = 3;

    public void run(String javaFile) throws IOException, InterruptedException {
        Path srcPath = Paths.get(javaFile);
        if (!Files.exists(srcPath)) {
            throw new IOException("源文件不存在: " + javaFile);
        }
        Path genPromptPath = Paths.get("prompt", "genTest-system.txt");
        Path fixPromptPath = Paths.get("prompt", "fixTest-system.txt");
        if (!Files.exists(genPromptPath) || !Files.exists(fixPromptPath)) {
            throw new IOException("未找到提示词文件 prompt/genTest-system.txt / fixTest-system.txt，请在 DevFlow 项目目录下运行");
        }
        String key = System.getenv("ZHIPU_API_KEY");
        if (key == null || key.isBlank()) {
            throw new IOException("未设置环境变量 ZHIPU_API_KEY");
        }
        List<String> jars = List.of("lib/junit-4.13.2.jar", "lib/hamcrest-core-1.3.jar");
        for (String jar : jars) {
            if (!Files.exists(Paths.get(jar))) {
                throw new IOException("缺少依赖 " + jar);
            }
        }

        String source = Files.readString(srcPath, StandardCharsets.UTF_8);
        String baseName = srcPath.getFileName().toString().replaceAll("\\.java$", "");
        String testClassName = baseName + "Test";
        String pkg = extractPackage(source);
        String fqTestName = pkg.isEmpty() ? testClassName : pkg + "." + testClassName;

        Path workDir = Paths.get("work", baseName);
        Path srcDir = workDir.resolve("src");
        Path classesDir = workDir.resolve("classes");
        Files.createDirectories(srcDir);
        Files.createDirectories(classesDir);

        Path srcFile = srcDir.resolve(baseName + ".java");
        Path testFile = srcDir.resolve(testClassName + ".java");
        Files.writeString(srcFile, source, StandardCharsets.UTF_8);

        String compileCp = String.join(";", jars);
        String runCp = classesDir.toAbsolutePath() + ";" + compileCp;

        LlmClient client = new LlmClient(key);
        List<String> log = new ArrayList<>();
        boolean pass = false;
        String lastOutput = "";
        int totalRounds = 0;

        System.out.println("目标类: " + baseName + ".java   测试类: " + testClassName);
        System.out.println("开始测试闭环（生成 → 编译 → 运行 → 修复，最多 " + (1 + MAX_FIX_ROUNDS) + " 轮）...");

        for (int round = 1; round <= 1 + MAX_FIX_ROUNDS; round++) {
            totalRounds = round;

            if (round == 1) {
                System.out.println("[第1轮] 正在调用 GLM 生成 JUnit4 测试类 ...");
                String genPrompt = Files.readString(genPromptPath, StandardCharsets.UTF_8);
                String out = client.chat(genPrompt, "被测类源代码：\n```java\n" + source + "\n```");
                String testCode = extractSection(out, "TESTCODE");
                if (testCode == null) {
                    throw new IOException("模型未返回测试代码（缺少 <<<TESTCODE>>> 分节），请重试");
                }
                testCode = normalizePackage(testCode, pkg);
                Files.writeString(testFile, testCode + "\n", StandardCharsets.UTF_8);
                log.add("第1轮：生成测试类 " + testClassName + ".java");
            } else {
                System.out.println("[第" + round + "轮] 失败信息回喂 GLM 修复 ...");
                String fixPrompt = Files.readString(fixPromptPath, StandardCharsets.UTF_8);
                String input = "被测类源代码：\n```java\n"
                        + Files.readString(srcFile, StandardCharsets.UTF_8)
                        + "\n```\n\n测试类源代码：\n```java\n"
                        + Files.readString(testFile, StandardCharsets.UTF_8)
                        + "\n```\n\n上一轮编译/运行输出：\n```\n" + lastOutput + "\n```";
                String out = client.chat(fixPrompt, input);

                String notes = extractSection(out, "NOTES");
                String testCode = extractSection(out, "TESTCODE");
                String sourceCode = extractSection(out, "SOURCECODE");
                if (testCode == null) {
                    log.add("第" + round + "轮：模型未返回修复代码，闭环终止");
                    System.out.println("[警告] 模型未返回 <<<TESTCODE>>>，闭环终止");
                    break;
                }
                testCode = normalizePackage(testCode, pkg);
                Files.writeString(testFile, testCode + "\n", StandardCharsets.UTF_8);
                if (sourceCode != null) {
                    Files.writeString(srcFile, normalizePackage(sourceCode, pkg) + "\n", StandardCharsets.UTF_8);
                }
                String brief = notes == null ? "(模型未给出说明)" : notes.replaceAll("\\s+", " ");
                if (brief.length() > 200) {
                    brief = brief.substring(0, 200) + "...";
                }
                log.add("第" + round + "轮修复说明: " + brief);
                System.out.println("  修复说明: " + brief);
            }

            // 编译被测类 + 测试类
            ProcResult cr = exec("javac", 60,
                    "-encoding", "UTF-8",
                    "-cp", compileCp,
                    "-d", classesDir.toAbsolutePath().toString(),
                    srcFile.toAbsolutePath().toString(),
                    testFile.toAbsolutePath().toString());
            if (cr.exitCode != 0) {
                lastOutput = "[编译失败]\n" + cr.output;
                log.add("第" + round + "轮：编译失败");
                System.out.println("  编译失败，输出已留作下一轮修复依据");
                continue;
            }

            // JUnitCore 运行测试
            ProcResult rr = exec("java", 120, "-cp", runCp, "org.junit.runner.JUnitCore", fqTestName);
            lastOutput = rr.output;
            String summary = extractSummary(rr.output);
            log.add("第" + round + "轮运行: " + summary);
            System.out.println("  运行结果: " + summary);

            if (rr.output.contains("OK (")) {
                pass = true;
                break;
            }
        }

        String finalSummary = pass
                ? "全部通过（共 " + totalRounds + " 轮）"
                : "仍有失败（已用尽 " + totalRounds + " 轮）";
        System.out.println("[结果] " + finalSummary);
        log.add("最终结果: " + finalSummary);

        // 生成闭环报告
        StringBuilder md = new StringBuilder();
        md.append("# gentest 测试闭环报告\n\n")
          .append("- 目标类：").append(baseName).append(".java\n")
          .append("- 测试类：").append(testClassName).append("\n")
          .append("- 执行轮次：").append(totalRounds).append("\n")
          .append("- 最终结果：").append(pass ? "全部测试通过" : "仍有失败（过程见 work/").append(baseName).append("）\n\n")
          .append("## 闭环过程\n\n");
        for (String line : log) {
            md.append("- ").append(line).append("\n");
        }
        md.append("\n## 最后一轮输出\n\n```\n").append(lastOutput).append("\n```\n");
        Path reportFile = workDir.resolve("report.md");
        Files.writeString(reportFile, md.toString(), StandardCharsets.UTF_8);
        System.out.println("闭环报告: " + reportFile.toAbsolutePath());
    }

    /** 提取 <<<TAG>>> ... <<<END>>> 分节，清洗可能的 markdown 围栏；不存在返回 null */
    private static String extractSection(String all, String tag) {
        String open = "<<<" + tag + ">>>";
        int start = all.indexOf(open);
        if (start < 0) {
            return null;
        }
        start += open.length();
        int end = all.indexOf("<<<END>>>", start);
        String content = end > start ? all.substring(start, end) : all.substring(start);
        return cleanFence(content);
    }

    /** 去掉模型可能多加的 Markdown 代码围栏 */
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

    /**
     * 归一化 package 声明，保证被测类与测试类的包一致：
     * 被测类在默认包时删除代码里的 package 行；否则强制统一为目标包。
     * （模型常不遵守"无包则不加 package"的规则，由工程侧兜底）
     */
    private static String normalizePackage(String code, String targetPkg) {
        String t = cleanFence(code);
        if (targetPkg.isEmpty()) {
            t = t.replaceAll("(?m)^\\s*package\\s+[\\w.]+\\s*;\\s*\\r?\\n?", "").trim();
        } else if (!Pattern.compile("(?s).*package\\s+" + targetPkg.replace(".", "\\.") + "\\s*;.*")
                .matcher(t).matches()) {
            if (Pattern.compile("(?m)^\\s*package\\s+[\\w.]+\\s*;").matcher(t).find()) {
                t = t.replaceFirst("(?m)^\\s*package\\s+[\\w.]+\\s*;", "package " + targetPkg + ";");
            } else {
                t = "package " + targetPkg + ";\n\n" + t;
            }
        }
        return t;
    }

    private static String extractPackage(String source) {
        Matcher m = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;").matcher(source);
        return m.find() ? m.group(1) : "";
    }

    /** 从 JUnitCore 输出解析结果摘要 */
    private static String extractSummary(String junitOutput) {
        Matcher ok = Pattern.compile("OK \\((\\d+) tests?\\)").matcher(junitOutput);
        if (ok.find()) {
            return "OK（" + ok.group(1) + " 个测试全部通过）";
        }
        Matcher tr = Pattern.compile("Tests run: (\\d+),\\s*Failures: (\\d+)").matcher(junitOutput);
        if (tr.find()) {
            return "Tests run: " + tr.group(1) + ", Failures: " + tr.group(2);
        }
        return "（未解析到结果摘要）";
    }

    /** 执行外部命令，合并 stderr 输出，限时防死循环 */
    private static ProcResult exec(String command, int timeoutSec, String... args)
            throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>();
        cmd.add(command);
        for (String a : args) {
            cmd.add(a);
        }
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        boolean finished = p.waitFor(timeoutSec, TimeUnit.SECONDS);
        if (!finished) {
            p.destroyForcibly();
            return new ProcResult(-1, "[超时] 命令执行超过 " + timeoutSec + " 秒被终止");
        }
        String output = new String(p.getInputStream().readAllBytes(), Charset.defaultCharset());
        return new ProcResult(p.exitValue(), output);
    }

    private static class ProcResult {
        final int exitCode;
        final String output;

        ProcResult(int exitCode, String output) {
            this.exitCode = exitCode;
            this.output = output;
        }
    }
}
