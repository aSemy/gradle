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

/**
 * Gradle's property annotations carry a {@code kotlin.annotation.Target} meta-annotation so that
 * they can be applied to a Kotlin property. Java consumers must not pay for that: javac reports
 * "unknown enum constant AnnotationTarget.PROPERTY" when kotlin-stdlib is not readable, and that
 * warning is not gated behind any -Xlint category, so it fails a -Werror build.
 */
@Issue("https://github.com/gradle/gradle/issues/28459")
class JavaTaskPropertyAnnotationsIntegrationTest extends AbstractIntegrationSpec {

    def "a Java task using Gradle's property annotations compiles against gradleApi() under -Werror"() {
        given:
        buildFile """
            plugins {
                id 'java-gradle-plugin'
            }
            tasks.withType(JavaCompile).configureEach {
                options.compilerArgs << "-Werror" << "-Xlint:all" << "-Xlint:-options" << "-Xlint:-serial" << "-Xlint:-try"
            }
            gradlePlugin {
                plugins {
                    myPlugin {
                        id = 'my-plugin'
                        implementationClass = 'MyPlugin'
                    }
                }
            }
        """
        file("src/main/java/MyPlugin.java") << """
            import org.gradle.api.DefaultTask;
            import org.gradle.api.Plugin;
            import org.gradle.api.Project;
            import org.gradle.api.file.RegularFileProperty;
            import org.gradle.api.provider.Property;
            import org.gradle.api.tasks.Input;
            import org.gradle.api.tasks.Internal;
            import org.gradle.api.tasks.Nested;
            import org.gradle.api.tasks.Optional;
            import org.gradle.api.tasks.OutputFile;
            import org.gradle.api.tasks.TaskAction;

            public abstract class MyPlugin implements Plugin<Project> {

                public interface Params {
                    @Input
                    Property<String> getNestedMessage();
                }

                public static abstract class MyTask extends DefaultTask {
                    @Input
                    public abstract Property<String> getMessage();

                    @Input
                    @Optional
                    public abstract Property<String> getOptionalMessage();

                    @Nested
                    public abstract Params getParams();

                    @Internal
                    public abstract Property<String> getInternalMessage();

                    @OutputFile
                    public abstract RegularFileProperty getOutputFile();

                    @TaskAction
                    public void run() {
                        System.out.println(getMessage().get());
                    }
                }

                @Override
                public void apply(Project project) {
                    project.getTasks().register("myTask", MyTask.class);
                }
            }
        """

        expect:
        succeeds("compileJava")
    }
}
