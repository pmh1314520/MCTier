pluginManagement {
    repositories {
        // 国内镜像仅在 Termux 本机构建时启用；云端 CI 无此路径，直接走官方源（避免海外访问阿里云超时）
        if (File("/data/data/com.termux/files/usr/bin/aapt2").exists()) {
            maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
            maven { url = uri("https://maven.aliyun.com/repository/google") }
            maven { url = uri("https://maven.aliyun.com/repository/public") }
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // 同上：仅 Termux 本机构建走阿里云镜像
        if (File("/data/data/com.termux/files/usr/bin/aapt2").exists()) {
            maven { url = uri("https://maven.aliyun.com/repository/google") }
            maven { url = uri("https://maven.aliyun.com/repository/public") }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "MCTier-Android"
include(":app")
