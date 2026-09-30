/*
 * Copyright 2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.gradle.integtests

import org.gradle.integtests.fixtures.AbstractIntegrationSpec
import spock.lang.Issue

@Issue("https://github.com/gradle/gradle/issues/28459")
class KotlinTaskPropertyAnnotationsIntegrationTest extends AbstractIntegrationSpec {

    def "reads a Kotlin task property annotated on its getter"() {
        given:
        kotlinTaskWith("@get:Input")

        expect:
        succeeds("myTask")
        file("build/out.txt").text == "hello"
    }

    def "up-to-date checking tracks a Kotlin task property annotated on its getter"() {
        given:
        // Note: `@all:` is not exercised here because the Kotlin DSL script compiler still uses a
        // language version below 2.4, where that use-site target does not exist yet.
        kotlinTaskWith("@get:Input", 'providers.gradleProperty("message").getOrElse("hello")')

        when:
        succeeds("myTask")
        then:
        executedAndNotSkipped(":myTask")

        when:
        succeeds("myTask")
        then:
        skipped(":myTask")

        when:
        succeeds("myTask", "-Pmessage=goodbye")
        then:
        executedAndNotSkipped(":myTask")
        file("build/out.txt").text == "goodbye"
    }

    def "supports annotations without a use-site target, alongside @get:"() {
        given:
        buildKotlinFile """
            interface Params {
                @Input
                val nestedMessage: Property<String>
            }

            abstract class MyTask : DefaultTask() {
                @Input
                abstract val message: Property<String>

                @Input
                @Optional
                abstract val optionalMessage: Property<String>

                @Input
                val derived: Provider<String> get() = message.map { it.uppercase() }

                @Nested
                abstract val params: Params

                @get:Input
                abstract val prefixed: Property<String>

                @OutputFile
                abstract val outputFile: RegularFileProperty

                @TaskAction
                fun run() {
                    val f = outputFile.get().asFile
                    f.parentFile.mkdirs()
                    f.writeText(listOf(message.get(), derived.get(), params.nestedMessage.get(), prefixed.get()).joinToString(","))
                }
            }

            tasks.register<MyTask>("myTask") {
                message = providers.gradleProperty("message").getOrElse("hello")
                params.nestedMessage = providers.gradleProperty("nested").getOrElse("nested")
                prefixed = "prefixed"
                outputFile = layout.buildDirectory.file("out.txt")
            }
        """

        expect:
        succeeds("myTask")
        file("build/out.txt").text == "hello,HELLO,nested,prefixed"
    }

    def "tracks an un-prefixed #description as a task input"() {
        given:
        buildKotlinFile """
            interface Params {
                @Input
                val nestedMessage: Property<String>
            }

            abstract class MyTask : DefaultTask() {
                @Input
                abstract val message: Property<String>

                @Nested
                abstract val params: Params

                @OutputFile
                abstract val outputFile: RegularFileProperty

                @TaskAction
                fun run() {
                    val f = outputFile.get().asFile
                    f.parentFile.mkdirs()
                    f.writeText(message.get() + "," + params.nestedMessage.get())
                }
            }

            tasks.register<MyTask>("myTask") {
                message = providers.gradleProperty("message").getOrElse("hello")
                params.nestedMessage = providers.gradleProperty("nested").getOrElse("nested")
                outputFile = layout.buildDirectory.file("out.txt")
            }
        """

        when:
        succeeds("myTask")
        then:
        executedAndNotSkipped(":myTask")

        when:
        succeeds("myTask")
        then:
        skipped(":myTask")

        when:
        succeeds("myTask", changedInput)
        then:
        executedAndNotSkipped(":myTask")

        where:
        description        | changedInput
        "property"         | "-Pmessage=goodbye"
        "nested property"  | "-Pnested=elsewhere"
    }


    def "supports @Option without a use-site target"() {
        given:
        buildKotlinFile """
            import org.gradle.api.tasks.options.Option

            abstract class MyTask : DefaultTask() {
                @Option(option = "message", description = "The message to write")
                @Input
                abstract val message: Property<String>

                @OutputFile
                abstract val outputFile: RegularFileProperty

                @TaskAction
                fun run() {
                    val f = outputFile.get().asFile
                    f.parentFile.mkdirs()
                    f.writeText(message.get())
                }
            }

            tasks.register<MyTask>("myTask") {
                message = "default"
                outputFile = layout.buildDirectory.file("out.txt")
            }
        """

        expect:
        succeeds("myTask", "--message", "from-the-command-line")
        file("build/out.txt").text == "from-the-command-line"
    }

    def "supports @InputArtifact without a use-site target"() {
        given:
        file("input.txt") << "hello"
        buildKotlinFile """
            import org.gradle.api.artifacts.transform.TransformParameters

            abstract class Reverse : TransformAction<TransformParameters.None> {
                @InputArtifact
                abstract val input: Provider<FileSystemLocation>

                override fun transform(outputs: TransformOutputs) {
                    val file = input.get().asFile
                    outputs.file(file.name + ".reversed").writeText(file.readText().reversed())
                }
            }

            val artifactType = Attribute.of("artifactType", String::class.java)
            val cp = configurations.create("cp")

            dependencies {
                registerTransform(Reverse::class) {
                    from.attribute(artifactType, "txt")
                    to.attribute(artifactType, "reversed")
                }
                add("cp", files("input.txt"))
            }

            abstract class ShowTask : DefaultTask() {
                @InputFiles
                abstract val transformed: ConfigurableFileCollection

                @OutputFile
                abstract val outputFile: RegularFileProperty

                @TaskAction
                fun run() {
                    val f = outputFile.get().asFile
                    f.parentFile.mkdirs()
                    f.writeText(transformed.files.joinToString(",") { it.readText() })
                }
            }

            tasks.register<ShowTask>("resolve") {
                transformed.from(cp.incoming.artifactView {
                    attributes.attribute(artifactType, "reversed")
                }.files)
                outputFile = layout.buildDirectory.file("out.txt")
            }
        """

        expect:
        succeeds("resolve")
        file("build/out.txt").text == "olleh"
    }

    private void kotlinTaskWith(String inputAnnotation, String messageValue = '"hello"') {
        buildKotlinFile """
            abstract class MyTask : DefaultTask() {
                $inputAnnotation
                var message: String = "default"

                @get:OutputFile
                abstract val outputFile: RegularFileProperty

                @TaskAction
                fun run() {
                    val file = outputFile.get().asFile
                    file.parentFile.mkdirs()
                    file.writeText(message)
                }
            }

            tasks.register<MyTask>("myTask") {
                message = $messageValue
                outputFile = layout.buildDirectory.file("out.txt")
            }
        """
    }
}
