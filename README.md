# MessCollection

为 GTNH 附属模组管理依赖版本的 Gradle 插件。默认从 [DreamAssemblerXXL](https://github.com/GTNewHorizons/DreamAssemblerXXL/tree/master/releases/manifests) 读取整合包清单，支持旧版 `github_mods` / `external_mods` 以及 schema 2 的 `mods.*.version_tag`。下载缓存和导出的版本表都放在根项目的 `build/messcollection/`。

## 使用 GitHub Release

在消费项目的 `settings.gradle.kts` 合并以下配置。Gradle 会读取 Release 中的 `.module` 元数据和插件 JAR。首次使用需要联网，之后可以复用 Gradle 缓存。受限网络环境也可以使用下文的本地 Maven 分发包。

```kotlin
pluginManagement {
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.messthings.messcollection" ||
                requested.id.id == "com.messthings.messcollection.settings") {
                useModule("com.messthings.gradle:MessCollection:${requested.version}")
            }
        }
    }
    repositories {
        ivy {
            name = "MessCollectionReleases"
            url = uri("https://github.com/MessThings/MessCollection/releases/download")
            patternLayout { artifact("v[revision]/[artifact]-[revision](-[classifier]).[ext]") }
            metadataSources { gradleMetadata() }
            content { includeModule("com.messthings.gradle", "MessCollection") }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
```

在 `build.gradle.kts` 中声明项目插件。

```kotlin
plugins {
    id("com.messthings.messcollection") version "1.0.1"
}
```

若同时使用 Settings 插件，只在 Settings 插件上声明版本。下文的源码接入与本地 Maven 方式可独立使用，无需上述 Release 解析规则。

## 接入本地源码

在消费项目的 `settings.gradle.kts` 已有的 `pluginManagement` 中加入 `includeBuild`。下面假设两个仓库位于同一父目录。保留项目原有的插件仓库、GTNH 插件和模组 Maven 仓库。

```kotlin
pluginManagement {
    includeBuild("../MessCollection")
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}
```

在 `build.gradle.kts` 中用下面的项目插件替换 Elytra。若还使用 GTNH 的 convention 插件，应先应用 MessCollection，保证 `dependencies.gradle` 执行时已经能找到扩展。

```kotlin
plugins {
    id("com.messthings.messcollection")
    java
}

messCollection {
    gtnhVersion = "2.9.0"
}

dependencies {
    implementation(messCollection.gtnhDev("GT5-Unofficial"))
    compileOnly(messCollection.gtnh("NotEnoughItems", "dev"))
}
```

如果外部脚本在 `build.gradle.kts` 正文之前已读取依赖，请在消费项目的 `gradle.properties` 中设置版本，省略上面的 `messCollection { ... }`。也可以在外部脚本首次查询之前设置版本。第一次查找后版本与刷新策略锁定，避免混用两套依赖。

```properties
messCollection.gtnhVersion=2.9.0
```

### 从 Elytra 或 MessTech 的本地表迁移

- 从 v1.0.1 开始，插件不再读写 `gradle/gtnh/` 和 `.gradle/messcollection/`。升级后首次联网构建会重新下载清单。需要保留自定义版本时，先备份旧表，再把副本放到 `build/messcollection/2.9.0.properties`。
- `elytraModpackVersion` 与 `messCollection` 指向同一扩展，兼容 `gtnhVersion`、`manifestNoCache`、`attachManifestVersionToJar`、`gtnh`、`gtnhdev` 和下标查询。旧的 `elytra.manifest.version` 可作为版本属性后备。不要在同一个项目里同时应用两个插件。
- 原来手写读取 properties 的项目可以删除那段读取逻辑，在 Groovy 的 `dependencies.gradle` 中保留已有的依赖声明和以下辅助函数。

```groovy
String gtnhDev(String name, String classifier = "dev") {
    return messCollection.gtnh(name, classifier)
}

dependencies {
    implementation(gtnhDev("GT5-Unofficial"))
}
```

| 调用 | 用途 |
| --- | --- |
| `messCollection["GT5-Unofficial"]` | 查询版本，忽略 ID 大小写，缺少条目时直接报错 |
| `messCollection.gtnh("StructureLib")` | 返回无 classifier 的 `com.github.GTNewHorizons` 坐标 |
| `messCollection.gtnhDev("ModularUI2")` | 返回保留 Maven 构件名大小写的 dev 坐标 |
| `messCollection.coordinate("manifest-id", "ArtifactName", "dev")` | 同一 Maven 组下，分别指定清单 ID 和构件名 |
| `messCollection.modVersions` | 只读版本表，键为小写 |
| `attachManifestVersionToJar = true` | 给主 jar 任务的版本追加 `+整合包版本`，默认关闭 |

外部模组可能使用其他 Maven 组名。此时只查询版本，在项目中自行指定 group 和 artifact。

## 固定与更新版本

普通构建会自动缓存 JSON。需要导出版本表时，在消费项目根目录执行以下命令。请将 `/build/` 加入 `.gitignore`，无需提交生成文件。

```powershell
.\gradlew.bat updateGtnhLock
.\gradlew.bat --offline compileJava
```

准备切换整合包时，可以先导出指定版本的表，再更改项目版本。下面以 2.9.0 为例。

```powershell
.\gradlew.bat updateGtnhLock "-PmessCollection.updateVersion=2.9.0"
```

| 来源 | 规则 |
| --- | --- |
| `build/messcollection/<版本>.properties` | 正常构建的最高优先级，UTF-8、按键排序、无时间戳。只有显式更新任务会写入 |
| `build/messcollection/<版本>.json` | 项目根目录的原始下载缓存。缓存损坏时在线重取，离线报错 |
| 官方清单或镜像 | 无锁定表且需要下载时使用。可用 `messCollection.baseUrl` 指向存放 `<版本>.json` 的 HTTP(S) 目录 |

- `--offline` 禁止插件发出 HTTP 请求。离线执行更新任务会从有效 JSON 缓存重新导出版本表，缓存缺失则失败。Gradle 自身、插件及模组依赖仍需提前缓存。
- `manifestNoCache = true` 使在线配置跳过 JSON 缓存，保留锁定表优先级。`daily`、`nightly`、`experimental` 无锁时也会在重新配置时刷新。Gradle 复用配置缓存时不会重复执行配置，强制更新请用 `updateGtnhLock`。
- 下载失败、版本错配、未知格式或空模组列表均会报错。写入前先校验，用同目录临时文件替换，文件系统支持时采用原子移动。
- 默认的 `clean` 会删除 JSON 和版本表。清理后首次查询需要联网或手动恢复文件。若版本表有手工改动，清理前请另行备份。损坏的版本表需要移走后再重新导出。

## 可选的 Settings 版本目录

在 `settings.gradle.kts` 的 `pluginManagement` 之后使用 Settings 插件。显式列出别名和 Maven 构件名可以避免从小写 ID 猜测大小写。多个版本可以使用不同目录名称。

```kotlin
plugins {
    id("com.messthings.messcollection.settings")
}

messCollection.catalog("pack", "2.9.0", mapOf(
    "gregtech" to "GT5-Unofficial",
    "ae2" to "Applied-Energistics-2-Unofficial"
))
```

在项目中用 `pack.versions.gregtech.get()` 取版本，或用 `implementation(pack.gregtech)` 引用普通构件。需要 dev classifier 时可以用 `implementation(variantOf(pack.gregtech) { classifier("dev") })`。生成版本表的任务由项目插件提供。

## 构建和分发

插件的目标字节码为 Java 17，仓库包含 Gradle 9.7.1 Wrapper。以下命令在 MessCollection 根目录运行。

```powershell
.\gradlew.bat build pluginBundle
```

- `build/libs/` 包含插件 JAR 和源码包。
- `build/distributions/MessCollection-1.0.1-repository.zip` 包含本地 Maven 仓库、两套插件标记和本文档。解压到消费项目旁边的 `MessCollection-dist`，将 `includeBuild` 替换为下方仓库配置。保留 Maven Central 以解析 Gson 等依赖。

```kotlin
pluginManagement {
    repositories {
        maven { url = uri("../MessCollection-dist/maven") }
        mavenCentral()
        gradlePluginPortal()
    }
}
```

两个插件共用同一个 JAR，使用本地 Maven 仓库时只在首次加载插件处指定版本。

| 接入方式 | `settings.gradle.kts` 的 plugins 块 | `build.gradle.kts` 的 plugins 块 |
| --- | --- | --- |
| 仅项目插件 | 无需声明插件 | `id("com.messthings.messcollection") version "1.0.1"` |
| 同时使用两个插件 | `id("com.messthings.messcollection.settings") version "1.0.1"` | `id("com.messthings.messcollection")` |

如果两个地方都声明版本，Gradle 可能提示插件已加载且版本未知。使用源码 `includeBuild` 时两处都省略版本号。

接口设计参考 [Elytra Conventions](https://github.com/ElytraServers/elytra-conventions)，来源与许可见 [NOTICE.md](NOTICE.md)。
