# Java Call Parser

解析 JAR/Class 文件的函数调用关系，记录调用者和被调用者，数据写入 SQLite 数据库，提供灵活查询。

## 快速开始

```bash
# 构建
mvn package -DskipTests

# 解析 demo
java -jar target/java-call-parser-1.0-SNAPSHOT.jar parse \
  --internal 'com.myapp.*' demo/demo-app.jar --db demo/calls.db

# 查询所有函数
java -jar target/java-call-parser-1.0-SNAPSHOT.jar query --db demo/calls.db

# 查询外部函数（内置默认排除 JDK 基础类）
java -jar target/java-call-parser-1.0-SNAPSHOT.jar query \
  --type external --db demo/calls.db

# 自定义排除配置
java -jar target/java-call-parser-1.0-SNAPSHOT.jar query \
  --type external --db demo/calls.db --exclude demo/custom-exclude.yaml
```

## 命令参考

### `parse` — 解析 JAR/Class

```
java -jar ... parse [options] <input>
```

| 参数 | 说明 |
|------|------|
| `<input>` | JAR 文件 / class 文件 / 目录 |
| `--internal <pattern>` | 项目内包或类名（支持 `*` 通配符，可重复） |
| `--db <file>` | SQLite 数据库文件（默认 `calls.db`） |
| `--nested` | 分析嵌套 JAR（默认不分析） |
| `--nested-classes <pattern>` | 嵌套 JAR 中要处理的类（支持 `*`，可重复） |
| `--process <pattern>` | 目录扫描时限定处理的包（支持 `*`，可重复） |

示例：

```bash
# 解析单个 JAR，指定内部包
java -jar ... parse --internal 'com.myapp.*' myapp.jar

# 解析目录，只处理 com 开头的包
java -jar ... parse --internal 'com.myapp.*' --process 'com.*' /path/to/classes

# 启用嵌套 JAR 分析
java -jar ... parse --internal 'com.myapp.*' --nested \
  --nested-classes 'com.myapp.*' app.ear
```

解析阶段记录所有调用，不做排除过滤。

### `query` — 查询函数

```
java -jar ... query [options]
```

| 参数 | 说明 |
|------|------|
| `--db <file>` | SQLite 数据库文件（默认 `calls.db`） |
| `--class <pattern>` | 按类名筛选（支持 `*`，默认全部） |
| `--method <pattern>` | 按方法名筛选（支持 `*`，默认全部） |
| `--type <type>` | `internal` / `external` / `all`（默认 `all`） |
| `--exclude <file>` | 排除配置 YAML（与内置默认合并，去重） |

默认 `--type all` 时显示所有内外函数及其调用关系。使用 `--type external` 时自动应用内置默认排除过滤输出。

示例：

```bash
# 显示所有函数（默认）
java -jar ... query

# 只显示外部函数
java -jar ... query --type external

# 只显示内部函数
java -jar ... query --type internal

# 按类和方法筛选
java -jar ... query --class 'com.myapp.service.*' --method 'create*'

# 组合筛选+排除
java -jar ... query --type external --class 'com.thirdparty.*' --exclude my-exclude.yaml
```

输出格式：函数名 + `[internal/external]` 标签 + 调用来源（`<-`）+ 调用去向（`->`）+ 行号。

## 排除配置

### 内置默认（自动加载）

内置排除 26 条 JDK 基础类，位于 `src/main/resources/default-exclude.yaml`：

```yaml
- "java.lang.Object.*"
- "java.lang.String.*"
- "java.lang.StringBuilder.*"
- "java.lang.StringBuffer.*"
- "java.lang.Boolean.*"
- "java.lang.Integer.*"
- "java.lang.Long.*"
- "java.lang.Float.*"
- "java.lang.Double.*"
- "java.lang.Character.*"
- "java.lang.Byte.*"
- "java.lang.Short.*"
- "java.lang.Class.*"
- "java.lang.Math.*"
- "java.lang.System.*"
- "java.lang.Throwable.*"
- "java.lang.Enum.*"
- "java.lang.RuntimeException.*"
- "java.lang.NullPointerException.*"
- "java.lang.IndexOutOfBoundsException.*"
- "java.lang.ArithmeticException.*"
- "java.util.Objects.*"
- "java.util.Arrays.*"
- "java.util.Collections.*"
- "java.util.Iterator.*"
- "java.util.Map$Entry.*"
```

### 自定义排除

用户 YAML 与内置默认合并，去重。支持 `*` 通配符：

```yaml
# my-exclude.yaml
- "java.io.*"
- "java.time.*"
- "java.util.HashMap.*"
- "org.slf4j.*"
```

```bash
java -jar ... query --type external --exclude my-exclude.yaml
```

## 数据模型

SQLite 三表结构：

```
classes              methods               calls
├── id (PK)          ├── id (PK)           ├── id (PK)
├── name (UNIQUE)    ├── class_id (FK)     ├── caller_method_id (FK)
├── source_jar       ├── name              ├── callee_method_id (FK)
└── is_internal      └── descriptor        └── line_number
```

- `classes.name` — 全限定类名（如 `com.myapp.service.UserService`）
- `methods.descriptor` — JVM 方法描述符（如 `(Ljava/lang/String;)V`）
- `calls.line_number` — 调用处源代码行号（调试信息存在时记录）
- `classes.is_internal` — 是否匹配 `--internal` 指定的项目内包

## Demo 示例

`demo/` 目录包含一个示例项目：

| 类 | 包 | 角色 |
|----|----|------|
| `Application` | `com.myapp` | 内部入口 |
| `UserService` | `com.myapp.service` | 内部业务 |
| `Logger` | `com.myapp.util` | 内部工具 |
| `Result` | `com.myapp.model` | 内部模型 |
| `HttpClient` | `com.thirdparty` | 外部库 |
| `JsonParser` | `com.thirdparty` | 外部库 |

运行方式：

```bash
mvn package -DskipTests
java -jar target/java-call-parser-1.0-SNAPSHOT.jar parse \
  --internal 'com.myapp.*' demo/demo-app.jar --db demo/calls.db
java -jar target/java-call-parser-1.0-SNAPSHOT.jar query --db demo/calls.db
java -jar target/java-call-parser-1.0-SNAPSHOT.jar query \
  --type external --db demo/calls.db
```

## 构建

- Java 17+
- Maven 3.8+

```bash
mvn clean package -DskipTests
```

生成 uber-jar：`target/java-call-parser-1.0-SNAPSHOT.jar`
