package net.fabricmc.fabric.api.gametest.v1;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Facade: the part of Fabric's annotation the shared server game tests use, read by GameTests. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface GameTest {
    int maxTicks() default 20;
}
