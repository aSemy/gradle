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

package org.gradle.internal.reflect.annotations;

import org.jspecify.annotations.Nullable;

import java.beans.Introspector;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * The JVM has no element corresponding to a Kotlin property, so the Kotlin compiler cannot put an
 * annotation applied to a property on the property itself. Instead it emits a synthetic, static,
 * parameterless {@code void} method named after the property's getter plus {@code $annotations},
 * and hangs the annotations off that carrier method.
 *
 * <p>This matters for Gradle's property annotations, which declare
 * {@code kotlin.annotation.Target(AnnotationTarget.PROPERTY)} so that they can be written without a
 * use-site target. Such an annotation lands on a carrier rather than on the getter or the backing
 * field, so every place that reads property annotations has to look there too.
 */
public class KotlinPropertyAnnotations {

    private static final String ANNOTATIONS_SUFFIX = "$annotations";

    /**
     * The nested class the Kotlin compiler puts carriers into for an interface's properties, unless
     * compiled with {@code -jvm-default=no-compatibility}, where the carrier is a static method on
     * the interface itself and the primary lookup finds it.
     */
    private static final String DEFAULT_IMPLS = "DefaultImpls";

    private KotlinPropertyAnnotations() {
    }

    /**
     * Whether the given method is one of the carriers described above.
     *
     * <p>Being synthetic is deliberately not part of this test. Neither Java nor Groovy can declare
     * a synthetic method, so requiring it would put this behaviour out of reach of unit tests. The
     * name suffix is distinctive enough on its own.
     */
    public static boolean isAnnotationCarrier(Method method) {
        String name = method.getName();
        return Modifier.isStatic(method.getModifiers())
            && method.getReturnType() == void.class
            && method.getParameterCount() == 0
            && name.length() > ANNOTATIONS_SUFFIX.length()
            && name.endsWith(ANNOTATIONS_SUFFIX);
    }

    /**
     * The name of the JVM getter the given carrier holds annotations for.
     */
    public static String getterNameFor(Method carrier) {
        String name = carrier.getName();
        return name.substring(0, name.length() - ANNOTATIONS_SUFFIX.length());
    }

    /**
     * Recovers the Kotlin property name from the name of its JVM getter, for use in messages. A
     * {@code get} prefix is a JVM artifact and is stripped, while an {@code is} prefix is part of
     * the Kotlin property name itself.
     */
    public static String propertyNameFor(String getterName) {
        if (getterName.startsWith("get") && getterName.length() > 3) {
            return Introspector.decapitalize(getterName.substring(3));
        }
        return getterName;
    }

    /**
     * Finds the carrier holding the annotations of the property with the given JVM getter name,
     * declared by the given type, or {@code null} if there is none.
     */
    public static @Nullable Method findCarrier(Class<?> declaringType, String getterName) {
        String carrierName = getterName + ANNOTATIONS_SUFFIX;
        Method carrier = findCarrierOn(declaringType, carrierName);
        if (carrier != null) {
            return carrier;
        }
        if (declaringType.isInterface()) {
            for (Class<?> nestedType : declaringType.getDeclaredClasses()) {
                if (nestedType.getSimpleName().equals(DEFAULT_IMPLS)) {
                    carrier = findCarrierOn(nestedType, carrierName);
                    if (carrier != null) {
                        return carrier;
                    }
                }
            }
        }
        return null;
    }

    private static @Nullable Method findCarrierOn(Class<?> type, String carrierName) {
        for (Method method : type.getDeclaredMethods()) {
            if (method.getName().equals(carrierName) && isAnnotationCarrier(method)) {
                return method;
            }
        }
        return null;
    }
}
