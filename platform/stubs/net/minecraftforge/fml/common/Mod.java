package net.minecraftforge.fml.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Compile-only stand-in. Forge 1.8–1.12 reads {@code modid}; Forge 1.13+ reads {@code value}.
 * Both elements are required on the universal Forge entry. This type is not packaged.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Mod {
    String value();
    String modid();
    String name() default "";
    String version() default "";
    boolean clientSideOnly() default false;
    String acceptableRemoteVersions() default "";
    String acceptedMinecraftVersions() default "";

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.METHOD)
    @interface EventHandler {
    }
}
