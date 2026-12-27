plugins {
    java
    id("org.springframework.boot") version "4.2.0"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.myoxylog"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("org.postgresql:postgresql") // COPY for backups (BackupArchive)
    implementation("com.anthropic:anthropic-java:3.21.0")
    implementation("com.drewnoakes:metadata-extractor:2.22.0")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-resttestclient")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// The React build (frontend/dist) is served by Spring as static content.
// Run `npm run build` in ../frontend first; if dist is missing the backend still builds.
// frontend/public (manifest, icons, service worker) is also copied directly, so the PWA files are
// served (and tested) even without a frontend build; Vite copies the same files into dist.
tasks.processResources {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from("../frontend/dist") {
        into("static")
    }
    from("../frontend/public") {
        into("static")
    }
}

tasks.test {
    useJUnitPlatform()
    // A small heap like the server's, so photo processing that needs too much memory fails in tests.
    maxHeapSize = "384m"
}
