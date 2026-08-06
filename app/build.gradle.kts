import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

/**
 * Credenciais de assinatura, fora do controle de versao (ver .gitignore).
 * Geradas por `npm run keystore`. Sem o arquivo, o build de release ainda roda,
 * mas sai sem assinatura -- e o script scripts/apk.mjs aborta avisando.
 */
val propsAssinatura = Properties().apply {
    val arquivo = rootProject.file("keystore.properties")
    if (arquivo.exists()) arquivo.inputStream().use { load(it) }
}
val podeAssinar = propsAssinatura.getProperty("storeFile") != null

android {
    namespace = "br.edu.ifpb.sniffer"
    compileSdk = 35
    // Fixado na build-tools presente na maquina; evita download durante o build.
    buildToolsVersion = "34.0.0"

    defaultConfig {
        applicationId = "br.edu.ifpb.sniffer"
        minSdk = 29        // Android 10: MediaStore.Downloads sem SAF
        targetSdk = 35
        versionCode = 3
        versionName = "0.3.0"
    }

    signingConfigs {
        if (podeAssinar) {
            create("release") {
                storeFile = rootProject.file(propsAssinatura.getProperty("storeFile"))
                storePassword = propsAssinatura.getProperty("storePassword")
                keyAlias = propsAssinatura.getProperty("keyAlias")
                keyPassword = propsAssinatura.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Sufixo para o app de teste conviver com o de release no mesmo
            // aparelho. Sem isso, instalar um por cima do outro falha com
            // INSTALL_FAILED_UPDATE_INCOMPATIBLE (assinaturas diferentes).
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }

        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (podeAssinar) signingConfigs.getByName("release") else null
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
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.play.services)

    testImplementation(libs.junit)
}
