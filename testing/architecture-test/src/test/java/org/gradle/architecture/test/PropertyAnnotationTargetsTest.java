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

package org.gradle.architecture.test;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import java.lang.annotation.ElementType;
import java.lang.annotation.Target;
import java.util.Arrays;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static org.gradle.architecture.test.ArchUnitFixture.gradlePublicApi;

/**
 * A property annotation is applicable to a Kotlin property only if it declares
 * {@code kotlin.annotation.Target(AnnotationTarget.PROPERTY)} alongside its Java targets. Without
 * it, Kotlin users are forced to write {@code @get:}, and the annotation cannot be applied at all
 * to an abstract property, which has no backing field to fall back to.
 */
@AnalyzeClasses(packages = "org.gradle")
public class PropertyAnnotationTargetsTest {

    private static final DescribedPredicate<JavaClass> property_annotations =
        gradlePublicApi().and(describe("annotations targeting methods and fields", javaClass -> {
            if (!javaClass.isAnnotation()) {
                return false;
            }
            Target target = javaClass.reflect().getAnnotation(Target.class);
            if (target == null) {
                return false;
            }
            return Arrays.asList(target.value()).equals(Arrays.asList(ElementType.METHOD, ElementType.FIELD));
        }));

    @ArchTest
    public static final ArchRule property_annotations_are_applicable_to_kotlin_properties = classes()
        .that(are(property_annotations))
        .should(allowTheKotlinPropertyTarget());

    private static DescribedPredicate<JavaClass> are(DescribedPredicate<JavaClass> predicate) {
        return predicate;
    }

    private static ArchCondition<JavaClass> allowTheKotlinPropertyTarget() {
        return new ArchCondition<JavaClass>("declare @kotlin.annotation.Target(AnnotationTarget.PROPERTY)") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                kotlin.annotation.Target kotlinTarget = javaClass.reflect().getAnnotation(kotlin.annotation.Target.class);
                boolean allowsProperty = kotlinTarget != null
                    && Arrays.asList(kotlinTarget.allowedTargets()).contains(kotlin.annotation.AnnotationTarget.PROPERTY);
                events.add(new SimpleConditionEvent(javaClass, allowsProperty, String.format(
                    "%s does not declare @kotlin.annotation.Target(AnnotationTarget.PROPERTY), so it cannot be applied to a Kotlin property without a '@get:' prefix",
                    javaClass.getName())));
            }
        };
    }
}
