# Common Response Structure

数据交互结构标准化库 —— 基于 64 位位运算状态码的统一应答框架.

## 目录

- [Common Response Structure](#common-response-structure)
  - [目录](#目录)
  - [项目简介](#项目简介)
  - [交互结构说明](#交互结构说明)
    - [请求](#请求)
    - [应答](#应答)
  - [状态码编码结构](#状态码编码结构)
    - [位布局说明](#位布局说明)
    - [位运算公式](#位运算公式)
  - [有效性字典 (Vali)](#有效性字典-vali)
  - [操作分类枚举 (Type)](#操作分类枚举-type)
  - [项目编码配置](#项目编码配置)
    - [配置项](#配置项)
    - [读取优先级](#读取优先级)
    - [旧版项目编码自动识别](#旧版项目编码自动识别)
    - [Profile 配置](#profile-配置)
    - [配置示例](#配置示例)
  - [状态标识接口 (Status)](#状态标识接口-status)
    - [StatusInterface](#statusinterface)
    - [预定义供应商](#预定义供应商)
    - [bitOr 方法](#bitor-方法)
  - [核心数据类](#核心数据类)
    - [Response](#response)
    - [SimpleResponse](#simpleresponse)
    - [Meta](#meta)
    - [PageInfo](#pageinfo)
    - [PageRequest](#pagerequest)
  - [应答工厂 (Ok / Err)](#应答工厂-ok--err)
    - [Response 快捷方法](#response-快捷方法)
    - [Ok 扩展工厂](#ok-扩展工厂)
    - [Err 扩展工厂](#err-扩展工厂)
    - [方法家族说明](#方法家族说明)
  - [引入方式](#引入方式)
  - [使用示例](#使用示例)
    - [分页请求](#分页请求)
    - [快速应答](#快速应答)
    - [扩展应答](#扩展应答)

## 项目简介

`common-response-structure` 是一个轻量级 Java 库，为 API 服务提供标准化的数据交互结构.核心设计基于 **64 位位运算状态码**，将有效性（成功/失败）、操作类型（CRUD/登录/权限等）、项目编码和自定义业务编码编码到一个 long 型状态码中，同时提供丰富的应答工厂方法（Ok / Err）快速构建统一响应.

## 交互结构说明

### 请求

- 固定分页请求参数
  - 详见 [PageRequest](./src/main/java/io/github/fsixteen/common/structure/PageRequest.java)

    ```json
    {
        page: long, // 当前页位置(从0计), 默认为0
        size: long, // 当前页内容(记录)数, 默认为10
        ...: ... // 继承后的其他扩展内容
    }
    ```

### 应答

- 固定应答数据结构
  - 详见 [Response](./src/main/java/io/github/fsixteen/common/structure/Response.java)
    - `T` : 数据内容泛型
    - `E` : 扩展内容泛型

    ```json
    {
        code: long,  // long 64位状态码
        msg: String, // String 描述信息
        meta: {      // 元数据信息(可为null)
            data: T, // T 数据内容
            exts: E, // E 扩展内容
            page: {  // 分页信息(可为null)
                first: true, // boolean 是否首页
                last: true,  // boolean 是否尾页
                page: 0,  // long 当前页位置(从0计)
                size: 10, // long 当前页内容(记录)数
                sizeOfElements: 1, // long 当前页实际记录数
                totalElements: 1,  // long 总记录数
                totalPages: 1,     // long 总分页数
            }
        }
        total: 0 // Long 总记录数, 等价于 meta.page.totalElements 的快捷值
    }
    ```

    > 注意: `meta` 和 `total` 均可为 null.纯状态应答（无数据、无分页）时仅返回 `code` 和 `msg` 两个字段.

## 状态码编码结构

状态码使用 `long`（64 位）空间，通过位运算将多个维度的信息编码到一个数值中.

### 位布局说明

详见 [Constant.java](./src/main/java/io/github/fsixteen/common/structure/constants/Constant.java) 定义的常量.

| 字段                      | 位范围     | 位数 | 说明                                                  |
| ------------------------- | ---------- | ---- | ----------------------------------------------------- |
| **Vali** (有效性)         | Bits 0-1   | 2    | 错误(0) / 成功(1)                                     |
| **Type** (操作分类)       | Bits 2-9   | 8    | 33 个枚举常量（32 个业务操作 + 1 个内部占位）         |
| **Proj** (项目编码)       | Bits 10-21 | 12   | 项目编码，通过 `ProjectUtils` 读取配置获得            |
| **Buss** (自定义业务编码) | Bits 22-51 | 30   | 由调用方通过 `serviceCode` 参数指定（最多 2^30 个值） |

可视化布局:

```shell
63                   22_21         10_9         2_1     0
+----------------------+-------------+-----------+------+
|      BUSS(30)        |  PROJ(12)   |  TYPE(8)  | VALI |
+----------------------+-------------+-----------+------+
```

### 位运算公式

核心计算逻辑位于 [Status.java](./src/main/java/io/github/fsixteen/common/structure/extend/Status.java) 的 `bitOr` 方法:

```java
// ProjectUtils.getProjectCode() 返回原始项目编码，范围 0~4095
long projectCodeBits = ProjectUtils.getProjectCode() << 10;
code = (serviceCode << 22) | projectCodeBits | vali.code() | type.code()
```

其中 `Status.PROJECT_CODE` 在接口类加载时通过 `ProjectUtils.getProjectCode() << 10` 初始化一次，之后的调用共享该值.

`ProjectUtils` 负责读取并自动识别原始/旧版项目编码；无法识别时输出告警并返回 `Constant.DEFAULT_PROJECT_CODE(0)`.

## 有效性字典 (Vali)

枚举定义于 [Vali.java](./src/main/java/io/github/fsixteen/common/structure/extend/Vali.java)，占用最低 2 位空间.

| 枚举常量 | 位值 | 提示语 |
| -------- | ---- | ------ |
| ERROR    | 00   | 错误   |
| SUCCESS  | 01   | 成功   |

Vali 与 Type 组合时，消息拼接格式为 `type.msg() + vali.msg()`，例如 `"添加成功"`、`"删除失败"`.

## 操作分类枚举 (Type)

枚举定义于 [Type.java](./src/main/java/io/github/fsixteen/common/structure/extend/Type.java)，占用 8 位空间，每个枚举值步长为 `1 << 2 = 4`.

| #   | 枚举常量    | 消息          | 典型使用场景         |
| --- | ----------- | ------------- | -------------------- |
| 1   | GENERAL     | 操作          | 无特定分类的通用操作 |
| 2   | ARGS        | 参数          | 参数校验应答         |
| 3   | INSERT      | 添加          | 新增数据应答         |
| 4   | DELETE      | 删除          | 删除数据应答         |
| 5   | UPDATE      | 修改          | 修改数据应答         |
| 6   | SELECT      | 查询          | 查询数据应答         |
| 7   | REGIST      | 注册          | 用户注册应答         |
| 8   | RESET       | 重置          | 密码/数据重置应答    |
| 9   | LOGIN       | 登录          | 登录认证应答         |
| 10  | LOGOUT      | 登出          | 登出应答             |
| 11  | PERMISSION  | 权限          | 权限校验应答         |
| 12  | UPLOAD      | 上传          | 文件上传应答         |
| 13  | DOWNLOAD    | 下载          | 文件下载应答         |
| 14  | CHECK       | 检测          | 数据检测/校验应答    |
| 15  | WARNING     | 警告          | 警告信息             |
| 16  | START       | 开始          | 流程/任务开始        |
| 17  | PAUSE       | 暂停          | 流程/任务暂停        |
| 18  | STOP        | 结束          | 流程/任务结束        |
| 19  | NONDATA     | 暂无数据      | 查询无结果           |
| 20  | EXISTED     | 数据已存在    | 数据唯一性校验       |
| 21  | ENABLE      | 启用          | 启用状态变更         |
| 22  | DISABLE     | 禁用          | 禁用状态变更         |
| 23  | LOCK        | 锁定          | 锁定资源             |
| 24  | UNLOCK      | 解锁          | 解锁资源             |
| 25  | SEND        | 发送          | 消息/邮件发送        |
| 26  | APPROVE     | 审批          | 审批流程             |
| 27  | REJECT      | 驳回          | 驳回流程             |
| 28  | LOAD        | 导入          | 数据导入             |
| 29  | EXPORT      | 导出          | 数据导出             |
| 30  | ARCHIVE     | 归档          | 数据归档             |
| 31  | CANCEL      | 取消          | 取消操作             |
| 32  | PLACEHOLDER | 占位符/不使用 | 内部占位，不用于业务 |
| 33  | OTHERS      | 处理          | 兜底/其他操作        |

> 注意: `PLACEHOLDER` 是 `public` 枚举常量，但仅用于内部占位/测试，不属于对外业务操作；`Status` 未提供对应的预定义供应商.

## 项目编码配置

[ProjectUtils](./src/main/java/io/github/fsixteen/common/structure/utils/ProjectUtils.java) 负责读取 `project.code`，并自动识别原始项目编码或旧版已左移值。`Status` 内部会将原始项目编码左移 10 位后填入 **Proj 字段**（Bits 10-21，12 位）.

### 配置项

| 配置项         | 默认值 | 说明                                                  |
| -------------- | ------ | ----------------------------------------------------- |
| `project.code` | `0`    | 原始项目编码，范围 `0~4095`；兼容旧版已左移值自动识别 |

### 读取优先级

`project.code` 按以下顺序依次查找，找到第一个非空值即停止:

1. **环境变量** `PROJECT_CODE`（兼容旧名称 `__PROJECT_CODE__`）
2. **系统属性** `project.code`（即 `-Dproject.code=xxx`）
3. **Profile 配置文件**（仅当 `spring.profiles.active` 存在时）:
   - `/application-{profile}.yml` / `/application-{profile}.yaml`
   - `/application-{profile}.properties`
   - `/bootstrap-{profile}.yml` / `/bootstrap-{profile}.yaml`
   - `/bootstrap-{profile}.properties`
4. **基础配置文件**（按顺序）:
   - `/application.yml` / `/application.yaml`
   - `/application.properties`
   - `/bootstrap.yml` / `/bootstrap.yaml`
   - `/bootstrap.properties`
5. `project.code` 使用原始项目编号，范围 `0~4095`；大于 `4095` 且低 10 位为 `0` 时按旧版已左移值自动还原；无法识别时输出告警并返回 `0`.

### 旧版项目编码自动识别

旧版本允许把 `project.code` 配置成已经左移 10 位的值。例如原始编码 `42` 对应的旧配置是:

```text
42 << 10 = 43008
```

`1.2.0` 起自动识别旧版已左移值，无需额外配置参数。处理规则如下:

| `project.code` | 解析结果 | 说明                                   |
| -------------- | -------- | -------------------------------------- |
| `42`           | `42`     | 推荐的新配置                           |
| `1024`         | `1024`   | 有歧义，输出告警，按原始项目编码处理   |
| `2048`         | `2048`   | 有歧义，输出告警，按原始项目编码处理   |
| `3072`         | `3072`   | 有歧义，输出告警，按原始项目编码处理   |
| `43008`        | `42`     | 自动识别为旧版已左移值，输出告警       |
| `5000`         | `0`      | 非法值，输出告警，返回默认项目编码 `0` |
| `-1`           | `0`      | 非法值，输出告警，返回默认项目编码 `0` |

其中 `1024`、`2048`、`3072` 既是合法的原始项目编码，也是旧版已左移值，无法 100% 自动判断。当前策略是按原始项目编码处理并输出告警；如果它们实际是旧版值，请手工改为对应的原始编码 `1`、`2`、`3`.

### Profile 配置

Profile 的解析优先级如下:

- 环境变量 `SPRING_PROFILES_ACTIVE`（兼容旧名称 `__SPRING_PROFILES_ACTIVE__`）
- 系统属性 `spring.profiles.active`
- 基础配置文件中的 `spring.profiles.active`

`spring.profiles.active` 支持逗号分隔多个 Profile，例如 `dev,local`；后声明的 Profile 优先级更高.

配置文件支持 `.yml` / `.yaml` / `.properties` 格式。YAML 文件使用 SnakeYAML 解析，支持嵌套 key（如 `project.code` 会解析为 `project -> code` 的嵌套结构）。如果 SnakeYAML 不存在或 YAML 解析失败，对应文件会被忽略并输出告警，不影响后续配置读取.

### 配置示例

**新配置（推荐）:**

```yaml
project:
  code: 42
```

```properties
project.code=42
```

```bash
export PROJECT_CODE=42
# 兼容旧名称
export __PROJECT_CODE__=42
# 或
java -Dproject.code=42 -jar app.jar
```

**兼容旧版已左移配置:**

```yaml
project:
  code: 43008
```

```properties
project.code=43008
```

```bash
export PROJECT_CODE=43008
# 或
java -Dproject.code=43008 -jar app.jar
```

以上配置会自动还原为原始项目编码 `42`，并输出一次告警。建议尽快改为 `project.code: 42`.

## 状态标识接口 (Status)

### StatusInterface

详见 [StatusInterface.java](./src/main/java/io/github/fsixteen/common/structure/StatusInterface.java)，定义了状态码实体的基本契约:

```java
public interface StatusInterface extends Serializable {
    /** 获取 64 位状态码 */
    long code();
    /** 获取提示消息 */
    String msg();
}
```

### 预定义供应商

[Status.java](./src/main/java/io/github/fsixteen/common/structure/extend/Status.java) 接口通过 `Supplier<StatusInterface>` 提供了 **32 种业务操作 × 2 种有效性 = 64 个** 预定义常量（不包含 `PLACEHOLDER`）.每个常量名由 `操作枚举_有效性` 组成:

| 操作       | 成功供应商           | 失败供应商         |
| ---------- | -------------------- | ------------------ |
| GENERAL    | `GENERAL_SUCCESS`    | `GENERAL_ERROR`    |
| ARGS       | `ARGS_SUCCESS`       | `ARGS_ERROR`       |
| INSERT     | `INSERT_SUCCESS`     | `INSERT_ERROR`     |
| DELETE     | `DELETE_SUCCESS`     | `DELETE_ERROR`     |
| UPDATE     | `UPDATE_SUCCESS`     | `UPDATE_ERROR`     |
| SELECT     | `SELECT_SUCCESS`     | `SELECT_ERROR`     |
| REGIST     | `REGIST_SUCCESS`     | `REGIST_ERROR`     |
| RESET      | `RESET_SUCCESS`      | `RESET_ERROR`      |
| LOGIN      | `LOGIN_SUCCESS`      | `LOGIN_ERROR`      |
| LOGOUT     | `LOGOUT_SUCCESS`     | `LOGOUT_ERROR`     |
| PERMISSION | `PERMISSION_SUCCESS` | `PERMISSION_ERROR` |
| UPLOAD     | `UPLOAD_SUCCESS`     | `UPLOAD_ERROR`     |
| DOWNLOAD   | `DOWNLOAD_SUCCESS`   | `DOWNLOAD_ERROR`   |
| CHECK      | `CHECK_SUCCESS`      | `CHECK_ERROR`      |
| WARNING    | `WARNING_SUCCESS`    | `WARNING_ERROR`    |
| START      | `START_SUCCESS`      | `START_ERROR`      |
| PAUSE      | `PAUSE_SUCCESS`      | `PAUSE_ERROR`      |
| STOP       | `STOP_SUCCESS`       | `STOP_ERROR`       |
| NONDATA    | `NONDATA_SUCCESS`    | `NONDATA_ERROR`    |
| EXISTED    | `EXISTED_SUCCESS`    | `EXISTED_ERROR`    |
| ENABLE     | `ENABLE_SUCCESS`     | `ENABLE_ERROR`     |
| DISABLE    | `DISABLE_SUCCESS`    | `DISABLE_ERROR`    |
| LOCK       | `LOCK_SUCCESS`       | `LOCK_ERROR`       |
| UNLOCK     | `UNLOCK_SUCCESS`     | `UNLOCK_ERROR`     |
| SEND       | `SEND_SUCCESS`       | `SEND_ERROR`       |
| APPROVE    | `APPROVE_SUCCESS`    | `APPROVE_ERROR`    |
| REJECT     | `REJECT_SUCCESS`     | `REJECT_ERROR`     |
| LOAD       | `LOAD_SUCCESS`       | `LOAD_ERROR`       |
| EXPORT     | `EXPORT_SUCCESS`     | `EXPORT_ERROR`     |
| ARCHIVE    | `ARCHIVE_SUCCESS`    | `ARCHIVE_ERROR`    |
| CANCEL     | `CANCEL_SUCCESS`     | `CANCEL_ERROR`     |
| OTHERS     | `OTHERS_SUCCESS`     | `OTHERS_ERROR`     |

### bitOr 方法

`Status` 接口提供了 6 个 `bitOr` 静态方法重载，用于自定义组合状态码:

| 方法签名                                                    | 说明                                               |
| ----------------------------------------------------------- | -------------------------------------------------- |
| `bitOr(Type type, Vali vali)`                               | 基础组合，消息自动拼接为 `type.msg() + vali.msg()` |
| `bitOr(Type type, Vali vali, String msg)`                   | 组合并覆盖默认消息                                 |
| `bitOr(long serviceCode, Type type, Vali vali)`             | 附加自定义业务编码                                 |
| `bitOr(long serviceCode, Type type, Vali vali, String msg)` | 附加业务编码和自定义消息                           |
| `bitOr(long serviceCode, StatusInterface status)`           | 基于已有状态码附加业务编码                         |
| `bitOr(long serviceCode, long code, String msg)`            | 基于原始码值附加业务编码                           |

核心公式:

```java
// 最终状态码
// ProjectUtils.getProjectCode() 返回原始项目编码，范围 0~4095
long projectCodeBits = ProjectUtils.getProjectCode() << 10;
code = (serviceCode << 22) | projectCodeBits | vali.code() | type.code()
// 消息拼接逻辑
msg = (customMsg != null) ? customMsg : (type.msg() + vali.msg())
```

## 核心数据类

### Response

详见 [Response.java](./src/main/java/io/github/fsixteen/common/structure/Response.java)，基础应答数据结构，泛型参数 `<T, E>`:

| 字段  | 类型         | 说明                                                      |
| ----- | ------------ | --------------------------------------------------------- |
| code  | `long`       | 64 位状态码                                               |
| msg   | `String`     | 提示消息                                                  |
| meta  | `Meta<T, E>` | 元数据，包含 data、exts、page（可为 null）                |
| total | `Long`       | 总记录数，`meta.page.totalElements` 的快捷值（可为 null） |

### SimpleResponse

详见 [Response.java](./src/main/java/io/github/fsixteen/common/structure/Response.java) 内部类 `SimpleResponse<T>`，固定 `E = Void` 的简化版本，等同于 `Response<T, Void>`.适用于无需扩展数据（exts）的场景.

### Meta

详见 [Meta.java](./src/main/java/io/github/fsixteen/common/structure/Meta.java)，元数据容器:

| 字段 | 类型       | 说明                  |
| ---- | ---------- | --------------------- |
| data | `T`        | 数据内容（可为 null） |
| exts | `E`        | 扩展内容（可为 null） |
| page | `PageInfo` | 分页信息（可为 null） |

字段均标注 `@JsonInclude(NON_NULL)`，空值时不会出现在 JSON 中.

### PageInfo

详见 [PageInfo.java](./src/main/java/io/github/fsixteen/common/structure/PageInfo.java)，分页信息:

| 字段           | 类型      | 说明                  |
| -------------- | --------- | --------------------- |
| first          | `boolean` | 是否首页              |
| last           | `boolean` | 是否尾页              |
| page           | `long`    | 当前页位置（从 0 计） |
| size           | `long`    | 每页记录数            |
| sizeOfElements | `long`    | 当前页实际记录数      |
| totalElements  | `long`    | 总记录数              |
| totalPages     | `long`    | 总页数                |

其中 `totalPages`、`first`、`last`、`sizeOfElements` 在构造函数中根据 `page`、`size`、`totalElements` 自动计算.

### PageRequest

详见 [PageRequest.java](./src/main/java/io/github/fsixteen/common/structure/PageRequest.java)，请求分页 DTO，实现 `Serializable`:

| 字段 | 类型   | 默认值 | 说明                  |
| ---- | ------ | ------ | --------------------- |
| page | `long` | 0      | 当前页位置（从 0 计） |
| size | `long` | 10     | 每页记录数            |

可通过继承 `PageRequest` 扩展自定义查询参数，如搜索关键字、排序字段等.

## 应答工厂 (Ok / Err)

### Response 快捷方法

`Response.ok()` 系列直接委托给 `Ok.general()`，`Response.err()` 委托给 `Err.general()`:

| 方法                                                                            | 返回类型            | 说明                                |
| ------------------------------------------------------------------------------- | ------------------- | ----------------------------------- |
| `ok()`                                                                          | `SimpleResponse<T>` | 通用成功                            |
| `ok(T data)`                                                                    | `SimpleResponse<T>` | 通用成功 + 数据                     |
| `ok(T data, long totalElements)`                                                | `SimpleResponse<T>` | 通用成功 + 数据 + 总数              |
| `ok(T data, long page, long size, long totalElements)`                          | `SimpleResponse<T>` | 通用成功 + 分页                     |
| `ok(T data, String msg)`                                                        | `SimpleResponse<T>` | 通用成功 + 数据 + 自定义消息        |
| `ok(T data, long totalElements, String msg)`                                    | `SimpleResponse<T>` | 通用成功 + 数据 + 总数 + 自定义消息 |
| `ok(T data, long page, long size, long totalElements, String msg)`              | `SimpleResponse<T>` | 通用成功 + 分页 + 自定义消息        |
| `okWithSerc(long serviceCode)`                                                  | `SimpleResponse<T>` | 成功 + 自定义业务编码               |
| `okWithSerc(..., T data)`                                                       | `SimpleResponse<T>` | 成功 + 业务编码 + 数据              |
| `okWithSerc(..., T data, long totalElements)`                                   | `SimpleResponse<T>` | 成功 + 业务编码 + 数据 + 总数       |
| `okWithSerc(..., T data, long page, long size, long totalElements)`             | `SimpleResponse<T>` | 成功 + 业务编码 + 分页              |
| `okWithSerc(..., T data, String msg)`                                           | `SimpleResponse<T>` | 成功 + 业务编码 + 自定义消息        |
| `okWithSerc(..., T data, long totalElements, String msg)`                       | `SimpleResponse<T>` | 成功 + 业务编码 + 总数 + 自定义消息 |
| `okWithSerc(..., T data, long page, long size, long totalElements, String msg)` | `SimpleResponse<T>` | 成功 + 业务编码 + 分页 + 自定义消息 |
| `okWithExts(T data, E exts, ...)`                                               | `Response<T, E>`    | 成功 + 扩展数据                     |
| `okWithSercExts(long serviceCode, T data, E exts, ...)`                         | `Response<T, E>`    | 成功 + 业务编码 + 扩展数据          |

`err()` 系列完全相同，仅状态码从 SUCCESS 变为 ERROR.

### Ok 扩展工厂

详见 [Ok.java](./src/main/java/io/github/fsixteen/common/structure/extend/Ok.java)，提供 32 种业务操作类型的成功应答工厂方法，各操作委托至 `oks/` 子包对应的接口:

| 静态方法          | 委托目标                    | 状态码               |
| ----------------- | --------------------------- | -------------------- |
| `Ok.of()`         | `OkOf.of()`                 | `GENERAL_SUCCESS`    |
| `Ok.general()`    | `OkGeneral.general()`       | `GENERAL_SUCCESS`    |
| `Ok.insert()`     | `OkInsert.insert()`         | `INSERT_SUCCESS`     |
| `Ok.delete()`     | `OkDelete.delete()`         | `DELETE_SUCCESS`     |
| `Ok.update()`     | `OkUpdate.update()`         | `UPDATE_SUCCESS`     |
| `Ok.select()`     | `OkSelect.select()`         | `SELECT_SUCCESS`     |
| `Ok.login()`      | `OkLogin.login()`           | `LOGIN_SUCCESS`      |
| `Ok.logout()`     | `OkLogout.logout()`         | `LOGOUT_SUCCESS`     |
| `Ok.regist()`     | `OkRegist.regist()`         | `REGIST_SUCCESS`     |
| `Ok.reset()`      | `OkReset.reset()`           | `RESET_SUCCESS`      |
| `Ok.permission()` | `OkPermission.permission()` | `PERMISSION_SUCCESS` |
| `Ok.upload()`     | `OkUpload.upload()`         | `UPLOAD_SUCCESS`     |
| `Ok.download()`   | `OkDownload.download()`     | `DOWNLOAD_SUCCESS`   |
| `Ok.check()`      | `OkCheck.check()`           | `CHECK_SUCCESS`      |
| `Ok.warning()`    | `OkWarning.warning()`       | `WARNING_SUCCESS`    |
| `Ok.start()`      | `OkStart.start()`           | `START_SUCCESS`      |
| `Ok.pause()`      | `OkPause.pause()`           | `PAUSE_SUCCESS`      |
| `Ok.stop()`       | `OkStop.stop()`             | `STOP_SUCCESS`       |
| `Ok.nondata()`    | `OkNondata.nondata()`       | `NONDATA_SUCCESS`    |
| `Ok.existed()`    | `OkExisted.existed()`       | `EXISTED_SUCCESS`    |
| `Ok.enable()`     | `OkEnable.enable()`         | `ENABLE_SUCCESS`     |
| `Ok.disable()`    | `OkDisable.disable()`       | `DISABLE_SUCCESS`    |
| `Ok.lock()`       | `OkLock.lock()`             | `LOCK_SUCCESS`       |
| `Ok.unlock()`     | `OkUnlock.unlock()`         | `UNLOCK_SUCCESS`     |
| `Ok.send()`       | `OkSend.send()`             | `SEND_SUCCESS`       |
| `Ok.approve()`    | `OkApprove.approve()`       | `APPROVE_SUCCESS`    |
| `Ok.reject()`     | `OkReject.reject()`         | `REJECT_SUCCESS`     |
| `Ok.load()`       | `OkLoad.load()`             | `LOAD_SUCCESS`       |
| `Ok.export()`     | `OkExport.export()`         | `EXPORT_SUCCESS`     |
| `Ok.archive()`    | `OkArchive.archive()`       | `ARCHIVE_SUCCESS`    |
| `Ok.cancel()`     | `OkCancel.cancel()`         | `CANCEL_SUCCESS`     |
| `Ok.others()`     | `OkOthers.others()`         | `OTHERS_SUCCESS`     |

### Err 扩展工厂

详见 [Err.java](./src/main/java/io/github/fsixteen/common/structure/extend/Err.java)，与 Ok 结构完全对称，状态码从 SUCCESS 变更为 ERROR，委托至 `errs/` 子包.

### 方法家族说明

每个操作子接口（如 `OkGeneral`、`OkInsert`、`ErrGeneral`、`ErrInsert`）均提供 **4 组方法家族**，每组约 7 个重载:

| 家族             | 方法前缀                                                  | 重载数 | 返回类型            |
| ---------------- | --------------------------------------------------------- | ------ | ------------------- |
| **Base**         | `operation()`                                             | 7      | `SimpleResponse<T>` |
| **WithSerc**     | `operationWithSerc(long serviceCode)`                     | 7      | `SimpleResponse<T>` |
| **WithExts**     | `operationWithExts(T data, E exts)`                       | 6      | `Response<T, E>`    |
| **WithSercExts** | `operationWithSercExts(long serviceCode, T data, E exts)` | 7      | `Response<T, E>`    |

**Base 家族的 7 个重载签名为:**

```java
static <T> SimpleResponse<T> operation();                                                   // 无数据
static <T> SimpleResponse<T> operation(T data);                                             // 仅数据
static <T> SimpleResponse<T> operation(T data, long totalElements);                         // 数据 + 总数
static <T> SimpleResponse<T> operation(T data, long page, long size, long totalElements);   // 数据 + 分页
static <T> SimpleResponse<T> operation(T data, String msg);                                 // 数据 + 自定义消息
static <T> SimpleResponse<T> operation(T data, long totalElements, String msg);             // 数据 + 总数 + 自定义消息
static <T> SimpleResponse<T> operation(T data, long page, long size, long totalElements, String msg); // 数据 + 分页 + 自定义消息
```

**WithSerc 家族**在 Base 基础上增加 `long serviceCode` 首参数.
**WithExts 家族**使用 `(T data, E exts, ...)` 参数，返回 `Response<T, E>`（无 no-arg 版本）.
**WithSercExts 家族**组合业务编码和扩展数据.

## 引入方式

- Maven

```xml
<dependency>
    <groupId>io.github.fsixteen</groupId>
    <artifactId>common-response-structure</artifactId>
    <version>1.2.0</version>
</dependency>
```

- Gradle

```groovy
implementation group: 'io.github.fsixteen', name: 'common-response-structure', version: '1.2.0'
```

- Ivy

```xml
<dependency org="io.github.fsixteen" name="common-response-structure" rev="1.2.0"/>
```

> **可选依赖说明**
>
> `swagger-annotations` 和 `jackson-annotations` 在本库中均为可选依赖，不会自动传递给使用方.
>
> 如果使用方需要生成 OpenAPI/Swagger 文档，请根据技术栈自行显式提供以下依赖之一，并保持版本与 `springdoc` / `swagger-core` 一致:
>
> - Spring Boot 2 / `javax` 体系:
>
> ```xml
> <dependency>
>     <groupId>io.swagger.core.v3</groupId>
>     <artifactId>swagger-annotations</artifactId>
> </dependency>
> ```
>
> - Spring Boot 3 / `jakarta` 体系:
>
> ```xml
> <dependency>
>     <groupId>io.swagger.core.v3</groupId>
>     <artifactId>swagger-annotations-jakarta</artifactId>
> </dependency>
> ```
>
> 如果不需要 Swagger/OpenAPI 文档，可以不添加上述依赖；本库的响应结构仍可正常使用，但 `@Schema` 注解不会参与文档生成.

> **Java 版本兼容**
>
> JAR 采用 Multi-Release 形式：普通 class 为 Java 8 字节码，`module-info.class` 位于 `META-INF/versions/9`。Java 8 可按普通 classpath JAR 使用，Java 9+ 可按模块路径使用.

## 使用示例

### 分页请求

- 简单分页查询

  ```java
  import java.io.Serializable;

  import org.springdoc.api.annotations.ParameterObject;
  import org.springframework.context.annotation.Lazy;
  import org.springframework.web.bind.annotation.ModelAttribute;
  import org.springframework.web.bind.annotation.RequestMapping;
  import org.springframework.web.bind.annotation.RequestMethod;
  import org.springframework.web.bind.annotation.ResponseBody;
  import org.springframework.web.bind.annotation.RestController;

  import io.github.fsixteen.common.structure.PageRequest;
  import io.github.fsixteen.common.structure.Response;

  @Lazy
  @RestController
  public class Test {

      @ResponseBody
      @RequestMapping(value = { "/api/test" }, method = { RequestMethod.GET })
      public Response<Serializable, Void> test(@ParameterObject @ModelAttribute PageRequest page) {
          return Response.ok();
      }

  }
  ```

- 扩展分页查询
  - Extended Class

    ```java
    import io.github.fsixteen.common.structure.PageRequest;

    public class SearchPageRequest extends PageRequest {
        private static final long serialVersionUID = 1L;
        private String search;
        // GET/SET ......
    }
    ```

  - Controller

    ```java
    import java.io.Serializable;

    import org.springdoc.api.annotations.ParameterObject;
    import org.springframework.context.annotation.Lazy;
    import org.springframework.web.bind.annotation.ModelAttribute;
    import org.springframework.web.bind.annotation.RequestMapping;
    import org.springframework.web.bind.annotation.RequestMethod;
    import org.springframework.web.bind.annotation.ResponseBody;
    import org.springframework.web.bind.annotation.RestController;

    import io.github.fsixteen.common.structure.Response;
    import io.github.fsixteen.gitlab.code.counter.request.SearchPageRequest;

    @Lazy
    @RestController
    public class Test {

        @ResponseBody
        @RequestMapping(value = { "/api/test" }, method = { RequestMethod.GET })
        public Response<Serializable, Void> test(@ParameterObject @ModelAttribute SearchPageRequest page) {
            return Response.ok();
        }

    }
    ```

### 快速应答

- `Response.ok()` / `Response.err()` 用于快速构建“通用成功 / 通用失败”应答。
- 这一组方法不强调具体业务动作，只强调返回结构统一。
- 适用场景:
  - 你只想统一接口格式
  - 你暂时不需要区分“查询成功 / 新增失败 / 登录成功”等动作语义

  ```java
  import io.github.fsixteen.common.structure.Response;
  import io.github.fsixteen.common.structure.Response.SimpleResponse;

  // 1. 仅返回状态
  SimpleResponse<Void> ok1 = Response.ok();              // code=GENERAL_SUCCESS, msg="操作成功"
  SimpleResponse<Void> err1 = Response.err();            // code=GENERAL_ERROR, msg="操作错误"

  // 2. 返回数据
  SimpleResponse<Object> ok2 = Response.ok(data);
  SimpleResponse<Object> err2 = Response.err(data);

  // 3. 返回数据 + 总数
  SimpleResponse<Object> ok3 = Response.ok(data, 100L);
  SimpleResponse<Object> err3 = Response.err(data, 100L);

  // 4. 返回数据 + 分页
  SimpleResponse<Object> ok4 = Response.ok(data, 0L, 10L, 100L);
  SimpleResponse<Object> err4 = Response.err(data, 0L, 10L, 100L);

  // 5. 返回数据 + 自定义消息
  SimpleResponse<Object> ok5 = Response.ok(data, "处理完成");
  SimpleResponse<Object> err5 = Response.err(data, "处理失败");

  // 6. 带业务编码(serviceCode)
  SimpleResponse<Object> ok6 = Response.okWithSerc(1001L, data, "处理完成");
  SimpleResponse<Object> err6 = Response.errWithSerc(2001L, data, "处理失败");

  // 7. 带扩展内容(exts)
  Response<Object, Object> ok7 = Response.okWithExts(data, exts);
  Response<Object, Object> err7 = Response.errWithExts(data, exts, "处理失败");
  ```

- 从入口上看，快速应答可以分为 4 类:
  - 基础应答: `ok(...)` / `err(...)`
  - 业务编码应答: `okWithSerc(...)` / `errWithSerc(...)`
  - 扩展内容应答: `okWithExts(...)` / `errWithExts(...)`
  - 业务编码 + 扩展内容: `okWithSercExts(...)` / `errWithSercExts(...)`

- 如果你希望返回结果能直接表达“这是查询结果”“这是登录结果”“这是上传结果”，应使用下面的“扩展应答”。

### 扩展应答

- `Ok` / `Err` 是按“操作分类”组织的应答工厂。
- 它们和 `Response.ok/err` 的区别是: 除了成功和失败，还会把“动作语义”编码进状态码和默认消息中。
- 例如:
  - `Ok.insert()` 表达“添加成功”
  - `Err.login()` 表达“登录失败”
  - `Ok.select()` 表达“查询成功”

- 当前组件可直接使用的分类如下，`Ok` 和 `Err` 都有对应同名方法:

| 分类       | 成功入口                   | 失败入口                     | 典型场景      |
| ---------- | -------------------------- | ---------------------------- | ------------- |
| 通用       | `Ok.of()` / `Ok.general()` | `Err.of()` / `Err.general()` | 无明确动作    |
| 参数       | `Ok.args()`                | `Err.args()`                 | 参数校验      |
| 添加       | `Ok.insert()`              | `Err.insert()`               | 新增数据      |
| 删除       | `Ok.delete()`              | `Err.delete()`               | 删除数据      |
| 修改       | `Ok.update()`              | `Err.update()`               | 修改数据      |
| 查询       | `Ok.select()`              | `Err.select()`               | 查询数据      |
| 注册       | `Ok.regist()`              | `Err.regist()`               | 用户注册      |
| 重置       | `Ok.reset()`               | `Err.reset()`                | 密码/数据重置 |
| 登录       | `Ok.login()`               | `Err.login()`                | 登录认证      |
| 登出       | `Ok.logout()`              | `Err.logout()`               | 登出          |
| 权限       | `Ok.permission()`          | `Err.permission()`           | 权限校验      |
| 上传       | `Ok.upload()`              | `Err.upload()`               | 文件上传      |
| 下载       | `Ok.download()`            | `Err.download()`             | 文件下载      |
| 检测       | `Ok.check()`               | `Err.check()`                | 检查/校验     |
| 警告       | `Ok.warning()`             | `Err.warning()`              | 警告提示      |
| 开始       | `Ok.start()`               | `Err.start()`                | 流程开始      |
| 暂停       | `Ok.pause()`               | `Err.pause()`                | 流程暂停      |
| 结束       | `Ok.stop()`                | `Err.stop()`                 | 流程结束      |
| 暂无数据   | `Ok.nondata()`             | `Err.nondata()`              | 空结果        |
| 数据已存在 | `Ok.existed()`             | `Err.existed()`              | 唯一性冲突    |
| 启用       | `Ok.enable()`              | `Err.enable()`               | 启用状态      |
| 禁用       | `Ok.disable()`             | `Err.disable()`              | 禁用状态      |
| 锁定       | `Ok.lock()`                | `Err.lock()`                 | 锁定资源      |
| 解锁       | `Ok.unlock()`              | `Err.unlock()`               | 解锁资源      |
| 发送       | `Ok.send()`                | `Err.send()`                 | 消息发送      |
| 审批       | `Ok.approve()`             | `Err.approve()`              | 审批流转      |
| 驳回       | `Ok.reject()`              | `Err.reject()`               | 驳回流转      |
| 导入       | `Ok.load()`                | `Err.load()`                 | 数据导入      |
| 导出       | `Ok.export()`              | `Err.export()`               | 数据导出      |
| 归档       | `Ok.archive()`             | `Err.archive()`              | 数据归档      |
| 取消       | `Ok.cancel()`              | `Err.cancel()`               | 取消操作      |
| 其他       | `Ok.others()`              | `Err.others()`               | 兜底动作      |

- 每个分类都可以继续分为 4 个方法家族:
  - 基础版: 例如 `select(...)`
  - 带业务编码: 例如 `selectWithSerc(...)`
  - 带扩展内容: 例如 `selectWithExts(...)`
  - 带业务编码 + 扩展内容: 例如 `selectWithSercExts(...)`

- 下面以“查询分类”为例，给出一套完整用法。掌握这一组后，其他分类如 `insert / update / login / upload` 的用法完全类推。

  ```java
  import java.util.List;
  import java.util.Map;

  import io.github.fsixteen.common.structure.Response;
  import io.github.fsixteen.common.structure.Response.SimpleResponse;
  import io.github.fsixteen.common.structure.extend.Ok;
  import io.github.fsixteen.common.structure.extend.Err;

  public class UserQueryDemo {

      public SimpleResponse<List<String>> listUsers() {
          List<String> users = List.of("alice", "bob");

          // 查询成功: 主数据 + 分页信息
          return Ok.select(users, 0L, 10L, 2L);
      }

      public SimpleResponse<List<String>> listUsersWithServiceCode() {
          List<String> users = List.of("alice", "bob");

          // 查询成功: 附加自定义业务编码
          return Ok.selectWithSerc(10001L, users, 0L, 10L, 2L, "用户列表查询成功");
      }

      public Response<List<String>, Map<String, Object>> listUsersWithExts() {
          List<String> users = List.of("alice", "bob");
          Map<String, Object> exts = Map.of(
              "keyword", "ali",
              "orderBy", "createTime desc"
          );

          // 查询成功: 主数据 + 扩展数据 + 分页信息
          return Ok.selectWithExts(users, exts, 0L, 10L, 2L);
      }

      public SimpleResponse<Void> listUsersFailed() {
          // 查询失败: 自定义提示信息
          return Err.select(null, "查询失败: 数据源不可用");
      }

      public SimpleResponse<Void> listUsersEmpty() {
          // 查询无结果: 适合显式表达“成功执行但没有数据”
          return Ok.nondata(null, "暂无匹配用户");
      }
  }
  ```

- 实际选择时可以按下面理解:
  - 想要最简单的统一返回: 用 `Response.ok/err`
  - 想让返回值自带业务动作语义: 用 `Ok/Err`
  - 想返回额外字段: 用 `WithExts`
  - 想把细粒度业务编号编码进 `code`: 用 `WithSerc`
