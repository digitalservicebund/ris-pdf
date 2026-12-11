import org.gradle.kotlin.dsl.java
import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spotless)
    alias(libs.plugins.license.report)
    alias(libs.plugins.sonarqube)
    alias(libs.plugins.lombok)
    alias(libs.plugins.test.allure)

    id("checkstyle")
    id("jacoco")
}

group = "de.bund.digitalservice.ris"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
    maven {
        url = uri("https://maven.pkg.github.com/digitalservicebund/ris-html-transformation")
        credentials {
            username =
                System.getenv("GH_PACKAGES_REPOSITORY_USER")
                    ?: System.getenv("GITHUB_ACTOR")
            password =
                System.getenv("GH_PACKAGES_REPOSITORY_TOKEN")
                    ?: System.getenv("GITHUB_TOKEN")
        }
    }
}

val mockitoAgent = configurations.create("mockitoAgent")
dependencies {
    implementation(platform(libs.spring.boot.dependencies))

    implementation(libs.spring.boot.starter)
    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.restclient)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.flyway.postgresql)
    implementation(libs.spring.cloud.starter.kubernetes.client.config)

    implementation(libs.s3)
    implementation(libs.ris.html.transformation)
    implementation(libs.apache.client)
    implementation(libs.netty.nio.client)

    // CVE-2026-68497
    implementation(libs.jackson.core)
    implementation(libs.jackson.databind)

    // CVE-2026-102554
    implementation(libs.guava)

    // CVE-2026-5588
    implementation(libs.boundycastle)

    runtimeOnly(libs.postgresql)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.testcontainers)

    testImplementation(platform(libs.testcontainers.bom))
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.archunit.junit5)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.s3mock.testcontainers)
    testImplementation(libs.xmlunit.assertj3)

    testImplementation(platform(libs.allure.bom))
    testImplementation(libs.allure.jupiter)
    testImplementation(libs.allure.assertj)

    testRuntimeOnly(libs.logback.classic)
    testRuntimeOnly(libs.junit.platform.launcher)

    mockitoAgent(libs.mockito) { isTransitive = false }
}

tasks {
    val mockitoAgentPath = mockitoAgent.singleFile.absolutePath

    withType<Test>().configureEach {
        jvmArgumentProviders.add(
            CommandLineArgumentProvider {
                listOf("-javaagent:$mockitoAgentPath", "-Xshare:off")
            },
        )
    }

    withType<Test> {
        useJUnitPlatform()
    }
}

spotless {
    java {
        removeUnusedImports()
        googleJavaFormat()
        target("src/**/*.java")
    }
    kotlinGradle {
        ktlint()
    }
}

checkstyle {
    toolVersion = "13.8.0"
}

jacoco {
    toolVersion = "0.8.14"
}

tasks.named<JacocoReport>("jacocoTestReport") {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
    }
}

tasks.named<Checkstyle>("checkstyleMain") {
    source = sourceSets["main"].allJava
    configFile = rootProject.file("checkstyle/config-main.xml")
}

tasks.named<Checkstyle>("checkstyleTest") {
    source = sourceSets["test"].allJava
    configFile = rootProject.file("checkstyle/config-main.xml")
}

// Disable strict DocLint validation to prevent excessive Javadoc
// warnings in the pipeline and align with our Checkstyle rules.
tasks.withType<Javadoc> {
    val javadocOptions = options as StandardJavadocDocletOptions
    javadocOptions.addStringOption("Xdoclint:none", "-quiet")
}

licenseReport {
    // If there's a new dependency with a yet unknown license causing this task to fail
    // the license(s) will be listed in build/reports/dependency-license/dependencies-without-allowed-license.json
    allowedLicensesFile = File("$projectDir/allowed-licenses.json")
    filters =
        arrayOf(
            // With second arg true we get the default transformations:
            // https://github.com/jk1/Gradle-License-Report/blob/7cf695c38126b63ef9e907345adab84dfa92ea0e/src/main/resources/default-license-normalizer-bundle.json
            com.github.jk1.license.filter
                .LicenseBundleNormalizer(),
        )
}

tasks.getByName("sonar") {
    dependsOn("test")
    dependsOn("jacocoTestReport")
}

sonar {
    properties {
        // The project key is the original key, but Sonar shows the repository name anyway
        property("sonar.projectKey", "digitalservicebund_ris-pdf")
        property("sonar.organization", "digitalservicebund")
        property("sonar.host.url", "https://sonarcloud.io")
        property("sonar.token", System.getenv("SONAR_TOKEN"))

        val standardSources =
            sourceSets.main
                .get()
                .allSource.srcDirs
                .filter { it.exists() }

        val dynamicConfigs =
            fileTree(rootDir) {
                include("Dockerfile")
                include("*.kts")
                include(".github/workflows/**")
            }.files

        property("sonar.sources", (standardSources + dynamicConfigs).joinToString(","))

        // Exclude application bootstrap and logging classes
        property("sonar.coverage.exclusions", "**/Application.java,**/common/api/logging/**")
    }
}

tasks.getByName<Jar>("jar") {
    enabled = false
}

allure {
    version.set("2.46.0")
    adapter {
        autoconfigure.set(false)
        aspectjWeaver.set(false)
    }
}
