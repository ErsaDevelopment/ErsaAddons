plugins {
    java
    id("com.github.johnrengelman.shadow") version "8.1.1"
}

group = "dev.ersa"
version = "1.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("com.destroystokyo.paper:paper-api:1.16.5-R0.1-SNAPSHOT")
    compileOnly(files("libs/api-1.1.1.jar"))

    implementation("redis.clients:jedis:5.2.0")
    implementation("com.google.code.gson:gson:2.11.0")

    testImplementation("com.destroystokyo.paper:paper-api:1.16.5-R0.1-SNAPSHOT")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.slf4j:slf4j-simple:1.7.36")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(17)
}

tasks.test {
    useJUnitPlatform()
    systemProperty("ersa.redis.test", System.getProperty("ersa.redis.test", "false"))
    systemProperty("ersa.redis.host", System.getProperty("ersa.redis.host", "localhost"))
    systemProperty("ersa.redis.port", System.getProperty("ersa.redis.port", "6379"))
    systemProperty("ersa.redis.password", System.getProperty("ersa.redis.password", ""))
}

tasks.shadowJar {
    archiveClassifier.set("")

    relocate("redis.clients.jedis", "dev.ersa.redis.libs.jedis")
    relocate("org.apache.commons.pool2", "dev.ersa.redis.libs.pool2")
    relocate("com.google.gson", "dev.ersa.redis.libs.gson")
    relocate("org.json", "dev.ersa.redis.libs.json")

    exclude("org/slf4j/**")
    exclude("META-INF/maven/**")
    exclude("META-INF/*.SF")
    exclude("META-INF/*.DSA")
    exclude("META-INF/*.RSA")
    exclude("META-INF/LICENSE")
    exclude("META-INF/NOTICE")
    exclude("com/google/errorprone/**")
    exclude("dev/onix/**")
    exclude("dev/ersa/api/**")
    minimize()
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") {
        expand(props)
    }
}
