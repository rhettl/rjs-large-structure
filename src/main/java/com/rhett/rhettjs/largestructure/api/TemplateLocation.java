package com.rhett.rhettjs.largestructure.api;

/**
 * A known structure template identified by its namespace and path.
 * Mirrors Minecraft's ResourceLocation without depending on MC types.
 *
 * <pre>{@code
 * new TemplateLocation("minecraft", "rjs-large/castle/0_0_0")
 * }</pre>
 */
public record TemplateLocation(String namespace, String path) {}
