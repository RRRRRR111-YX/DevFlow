# DevFlow — AI 软件工程助手

基于 LLM Agent 的轻量软件工程工具：把《GIS软件工程》课程实验中掌握的结构化分析、UML 建模、数据库设计与单元测试方法，转化为 AI 辅助开发的自动化流程。

## 功能规划

| 命令 | 功能 | 状态 |
|------|------|------|
| `hello` | 验证 GLM API 连通性 | ✅ 已实现 |
| `analyze <需求文本>` | 需求描述 → 功能清单 + DFD(Mermaid) + 用例图/类图(PlantUML) + 建表 DDL | ✅ 已实现 |
| `gentest <Java文件>` | Agent 生成 JUnit 测试 → 编译运行 → 失败回喂修复闭环 | ✅ 已实现 |

## 效果展示（实测）

**analyze：业务需求自动生成的顶层数据流图**
（输入 `demo/需求-订货系统.txt`，v2 提示词规则，Mermaid 本地渲染，全程无人工修改）

![analyze 自动生成的订货系统 DFD](docs/dfd-v2.png)

**gentest：AI 测试闭环实测**
（输入 `demo/Calculator.java`——内置一处故意保留的实现错误 `substract` 方法写成 `result - 1`）

| 轮次 | 动作 | 运行结果 |
|------|------|----------|
| 第1轮 | AI 生成 7 个 JUnit 测试并自动运行 | Tests run: 7, Failures: 2 |
| 第2轮 | 失败输出回喂 AI，修复被测类 `substract` 的实现 bug | OK (7 tests) 全绿 |

完整闭环报告见 `work/Calculator/report.md`。

## 目录结构

```
DevFlow/
├── src/devflow/    Java 源码（CLI 入口 + LLM 客户端）
├── lib/            第三方 jar（Gson）
├── prompt/         提示词规范（从课程实验的建模规则提炼）
├── demo/           内置示例（Calculator 单元测试演示）
├── docs/           设计文档（DFD / UML / ER 图）
├── sql/            数据库脚本
└── README.md
```

## 环境要求

- JDK 11+（已验证 11.0.26）
- Git 2.x

## 快速开始

1. **申请 API Key**：注册 [智谱开放平台](https://open.bigmodel.cn)，创建 API Key（glm-4-flash 模型免费）。

2. **设置环境变量**（PowerShell）：

   ```powershell
   setx ZHIPU_API_KEY "你的Key"
   ```

   设置后重新打开终端生效。

3. **编译与运行**：

   ```powershell
   # 编译
   javac -encoding UTF-8 -cp "lib/gson-2.10.1.jar" -d out (Get-ChildItem src/devflow/*.java).FullName

   # 验证 API 连通性（直接运行，无需切换代码页）
   java -cp "out;lib/gson-2.10.1.jar" devflow.Main hello
   ```

## 开发日志

### 阶段2（2026-12-19 ~ 12-20）

- 实现 `gentest` 命令：测试闭环自动化——AI 生成 JUnit4 测试 → 本地 javac 编译 → JUnitCore 运行 → 失败输出回喂 AI 修复 → 循环至全部通过（最多 3 轮修复）
- **闭环实测（demo/Calculator.java）**：第1轮生成 7 个测试、暴露 2 个失败；第2轮 AI 修复被测类 substract 的 result-1 bug 并调整断言 → 第2轮 7 个测试全部通过
- 迭代过程中解决的真实工程问题：
  1. 模型输出混入 Markdown 代码围栏导致编译失败 → 分节提取统一清洗围栏
  2. 被测类在默认包时模型随机添加 package 声明 → 工程侧强制归一化 package
  3. AI 失败归因错误（测试准备数据用 multiply 从 0 构造非零值，AI 却反复修改被测类）→ 提示词引入"逐行手算推演"归因法
- 已知局限：glm-4-flash 偶发"迁就式修复"（把断言期望值改成凑绿的低价值断言，而非修正测试准备数据），归因表述与实际动作偶有出入；后续可引入断言弱化检测或换用更高档模型对比
- 工程保护：编译/运行限时（60s/120s）防死循环；每次闭环产出报告 `work/<类名>/report.md`

### 阶段1（2026-12-19）

- 实现 `analyze` 命令：需求文本 → 功能清单 + DFD(Mermaid) + 用例图 + 类图(PlantUML) + 建表 DDL
- 提示词规范落盘到 `prompt/analyze-system.txt`（DFD 建模规则、UML 语法约定、DDL 设计规范：单列主键/唯一约束/外键），规则来源于课程实验 2/3 的建模方法总结
- 输出解析采用自定义分节标记 `<<<SECTION>>>...<<<END>>>`，附代码围栏容错清洗
- 内置测试用例 `demo/需求-订货系统.txt`（实验2 订货系统，可对照教材图 2-6 的标准 DFD 验证生成质量）

### 阶段0（2026-12-19）

- 初始化仓库与目录骨架
- 实现 GLM Chat API 客户端（JDK HttpClient + Gson，无其他依赖）
- CLI 入口与 `hello` 连通性验证命令

## 技术选型说明

- **LLM**：智谱 GLM-4-Flash（免费、国内直连），HTTP 客户端使用 JDK 自带 `java.net.http.HttpClient`
- **JSON**：Gson（单 jar，无传递依赖）
- **测试**：JUnit 4（阶段2 引入 Console Launcher 实现测试闭环）
- **构建**：纯 javac 编译，不依赖 Maven；后续加 Web 壳时再引入 Spring Boot
