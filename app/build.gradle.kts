import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.services)
}

// Assinatura do APK final. Os dados da chave ficam em keystore.properties,
// na raiz do projeto, que NÃO vai para o Git (ver .gitignore). Sem esse
// ficheiro o release compila na mesma, mas sai sem assinatura.
val ficheiroChave: File = rootProject.file("keystore.properties")
val chave = Properties().apply {
    if (ficheiroChave.exists()) {
        ficheiroChave.inputStream().use { load(it) }
    }
}

android {
    namespace = "pt.ubi.di.pdm.vital"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "pt.ubi.di.pdm.vital"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (ficheiroChave.exists()) {
            create("release") {
                storeFile = rootProject.file(chave.getProperty("storeFile"))
                storePassword = chave.getProperty("storePassword")
                keyAlias = chave.getProperty("keyAlias")
                keyPassword = chave.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
            if (ficheiroChave.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        encoding = "UTF-8"
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)

    // Room - base de dados local SQLite (dados clínicos offline-first)
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)

    // LiveData / ViewModel - observacao reativa das tabelas
    implementation(libs.lifecycle.livedata)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.recyclerview)

    // Firebase - apenas comunicação e identificação familiar (dados clínicos não saem do aparelho)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)

    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}