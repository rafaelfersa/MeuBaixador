plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "br.meubaixador"
    compileSdk = 34
    defaultConfig {
        applicationId = "br.meubaixador"
        minSdk = 24
        targetSdk = 34
        versionCode = 9
        versionName = "1.8"
    }
    // Chave de assinatura fora do projeto, indicada por -PchaveArquivo e -PchaveSenha.
    val chave = providers.gradleProperty("chaveArquivo").orNull
    if (chave != null) {
        signingConfigs.create("propria") {
            storeFile = file(chave)
            storePassword = providers.gradleProperty("chaveSenha").get()
            keyAlias = "meubaixador"
            keyPassword = storePassword
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("propria")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // Um APK por tipo de processador, para o arquivo ficar menor.
    splits.abi {
        isEnable = true
        reset()
        include("arm64-v8a", "armeabi-v7a", "x86_64")
        isUniversalApk = false
    }
    // As ferramentas são executáveis dentro do APK: precisam ser extraídas na instalação.
    packaging { jniLibs { useLegacyPackaging = true } }
}
dependencies {
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1")
}

// Interrompe a geração do APK se aparecer qualquer permissão fora desta lista.
val permitidas = setOf(
    "INTERNET", "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_DATA_SYNC", "POST_NOTIFICATIONS",
    "WRITE_EXTERNAL_STORAGE", // só até o Android 9
    "READ_EXTERNAL_STORAGE", // incluída junto com a anterior pelo Android
).map { "android.permission.$it" }.toSet()
tasks.matching { it.name == "processReleaseMainManifest" || it.name == "processDebugMainManifest" }.configureEach {
    doLast {
        val manifestos = outputs.files.asFileTree.filter { it.name == "AndroidManifest.xml" }.files
        check(manifestos.isNotEmpty()) { "Manifesto final não encontrado para conferência." }
        val pedidas = manifestos.flatMap { m ->
            Regex("<uses-permission[^>]*?android:name=\"([^\"]+)\"").findAll(m.readText()).map { it.groupValues[1] }
        }.toSet()
        check((pedidas - permitidas).isEmpty()) { "Permissões não autorizadas: ${pedidas - permitidas}" }
    }
}
