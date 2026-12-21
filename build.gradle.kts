plugins {
    java
    id("org.springframework.boot")
    id("io.spring.dependency-management")
    id("com.diffplug.spotless")
}

group = "com.ducami"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
    val githubActor = providers.environmentVariable("GITHUB_ACTOR")
    val githubToken = providers.environmentVariable("GITHUB_TOKEN")
    if (githubActor.isPresent && githubToken.isPresent) {
        maven {
            url = uri("https://maven.pkg.github.com/dukkaebi/dukkaebi-common")
            credentials {
                username = githubActor.get()
                password = githubToken.get()
            }
            content {
                includeModule("com.ducami", "common-core")
                includeModule("com.ducami", "common-web")
                includeModule("com.ducami", "common-security")
                includeModule("com.ducami", "common-rabbitmq")
                includeModule("com.ducami", "dukkaebi-contracts")
            }
        }
    }
}

val commonVersion = providers.gradleProperty("commonVersion").get()
val springCloudVersion = providers.gradleProperty("springCloudVersion").get()
val archunitVersion = providers.gradleProperty("archunitVersion").get()

dependencyManagement {
    imports {
        mavenBom("org.springframework.cloud:spring-cloud-dependencies:$springCloudVersion")
    }
}

dependencies {
    implementation("com.ducami:common-core:$commonVersion")
    implementation("com.ducami:common-web:$commonVersion")
    implementation("com.ducami:common-security:$commonVersion")

    // --- common to every business service ---
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")
    runtimeOnly("org.postgresql:postgresql")

    // --- optional features (new-service.sh --with <feature> removes the leading "// ") ---
    // implementation("com.ducami:common-rabbitmq:$commonVersion") // @amqp
    // implementation("org.springframework.boot:spring-boot-starter-restclient") // @restclient

    // --- test ---
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("com.tngtech.archunit:archunit-junit5:$archunitVersion")
    testRuntimeOnly("com.h2database:h2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

tasks.withType<Test> {
    useJUnitPlatform()
    systemProperty("user.timezone", "UTC")
}

tasks.bootJar {
    archiveFileName.set("app.jar")
}

spotless {
    java {
        target("src/**/*.java")
        googleJavaFormat().aosp()
        removeUnusedImports()
        endWithNewline()
    }
}
