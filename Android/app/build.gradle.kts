

import java.io.BufferedOutputStream
import java.io.DataOutputStream

import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}



val palmResOutDir: Provider<Directory> = layout.buildDirectory.dir("generated/palmres")

android {
    namespace = "com.rickyone.palmtv"
    
    
    
    
    
    compileSdk = 36

    defaultConfig {
        










        
        
        
        
        
        applicationId = (project.findProperty("palmtvAppId") as String?) ?: "com.rickyone.palmtv"
        minSdk = 24
        targetSdk = 35
        


        versionCode = 3011010
        versionName = "3.11.10"

        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        







        val abiOverride = (project.findProperty("palmtvAbi") as String?)
            ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
        ndk {
            abiFilters += (abiOverride ?: listOf("arm64-v8a", "armeabi-v7a", "x86_64"))
        }
        externalNativeBuild {
            cmake {
                
                
                
                
                
                
                
                
                
                
                
                
                
                
                arguments += listOf("-DANDROID_STL=none")
                cFlags += listOf("-O2", "-fno-strict-aliasing")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    





    signingConfigs {
        create("release") {
            val ksFile = rootProject.file("keystore.properties")
            val p = Properties().apply { if (ksFile.exists()) ksFile.inputStream().use { load(it) } }
            val storePath = p.getProperty("storeFile")
            if (!storePath.isNullOrEmpty()) {
                storeFile = rootProject.file(storePath)
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            } else {
                




                logger.warn("[PalmTV] 未找到可用的 keystore.properties ⇒ 用 debug 密钥签名（仅供本地验证，请勿分发）")
                storeFile = File(System.getProperty("user.home"), ".android/debug.keystore")
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    





    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            
            
            
            
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += setOf(
            "META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/*.kotlin_module"
        )
        



    }

    
    
    
    
    
    
    
    
    
    
    sourceSets["main"].assets.srcDir(palmResOutDir)

    
    
    
    
    
    
    sourceSets["main"].jniLibs.srcDir("src/main/jniLibs")
}











val packPalmRes = tasks.register("packPalmRes") {
    description = "把台标/播放控件图标/应用图标打包成单个 palmres.dat"
    group = "build"

    val repo = project.rootDir.parentFile                     
    val logosDir = File(repo, "windows/logos/real")           
    val mediaDir = File(repo, "harmony/entry/src/main/resources/base/media")  
    val appIcon = File(project.projectDir, "src/main/res/mipmap-xxxhdpi/ic_launcher.png")
    
    
    
    val copyrightPng = File(repo, "copyright.png")
    
    val ctrl = linkedMapOf(
        "plyay" to "play",
        "pause" to "pause",
        "player_sound_on" to "sound_on",
        "player_sound_off" to "sound_off",
        "fullscreen" to "fullscreen",
        "window" to "window",
        "locked" to "locked",
        "unlock" to "unlock"
    )

    inputs.dir(logosDir).withPropertyName("logos")
    inputs.dir(mediaDir).withPropertyName("media")
    inputs.file(appIcon).withPropertyName("appIcon")
    inputs.file(copyrightPng).withPropertyName("copyrightPng")
    outputs.dir(palmResOutDir).withPropertyName("palmRes")

    doLast {
        val entries = LinkedHashMap<String, ByteArray>()
        logosDir.listFiles { f -> f.isFile && f.extension.equals("png", true) }
            ?.sortedBy { it.name }
            ?.forEach { entries["logo/" + it.nameWithoutExtension] = it.readBytes() }
        ctrl.forEach { (src, dst) ->
            val f = File(mediaDir, "$src.png")
            if (f.isFile) entries["ui/$dst"] = f.readBytes()
            else logger.warn("[packPalmRes] 缺少控件图标: $f")
        }
        entries["app/icon"] = appIcon.readBytes()
        
        if (copyrightPng.isFile) entries["app/copyright"] = copyrightPng.readBytes()
        else logger.warn("[packPalmRes] 缺少版权图标（关于页会不显示）: $copyrightPng")

        val out = File(palmResOutDir.get().asFile, "palmres.dat")
        out.parentFile.mkdirs()
        DataOutputStream(BufferedOutputStream(out.outputStream())).use { o ->
            o.write("PALMRES1\n".toByteArray(Charsets.US_ASCII))
            o.writeInt(entries.size)
            entries.forEach { (name, data) ->
                val nb = name.toByteArray(Charsets.UTF_8)
                o.writeShort(nb.size)
                o.write(nb)
                o.writeInt(data.size)
                o.write(data)
            }
        }
        val logoCount = entries.keys.count { it.startsWith("logo/") }
        logger.lifecycle(
            "[packPalmRes] ${out.name}: ${entries.size} 项（台标 $logoCount + 控件 ${ctrl.size} + 应用图标 1）" +
                "，${out.length() / 1024} KB → ${out.absolutePath}"
        )
    }
}


tasks.named("preBuild") { dependsOn(packPalmRes) }
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }
    .configureEach { dependsOn(packPalmRes) }

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    
    
    
    
    
    
    
    val media3 = "1.11.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-common:$media3")
    
    
    implementation("androidx.media3:media3-session:$media3")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
