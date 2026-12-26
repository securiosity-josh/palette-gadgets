package com.joshuaberry.palettegadgets.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks a public static method that takes a GameTestHelper as a test. {@link GameTestRegistration} finds and registers these. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface GameTest {
    /** Whether the test needs open sky. Others get a ceiling. */
    boolean skyAccess() default false;
}
