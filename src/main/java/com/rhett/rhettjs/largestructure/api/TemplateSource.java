package com.rhett.rhettjs.largestructure.api;

import java.util.List;

/**
 * Supplies the list of all known structure templates.
 *
 * <p>In practice this wraps {@code server.getStructureManager().listTemplates()}.
 * Defined as a SAM interface so Java consumers can pass a lambda.
 *
 * <pre>{@code
 * TemplateSource source = () ->
 *     server.getStructureManager().listTemplates()
 *         .map(loc -> new TemplateLocation(loc.getNamespace(), loc.getPath()))
 *         .collect(Collectors.toList());
 * }</pre>
 */
@FunctionalInterface
public interface TemplateSource {
    List<TemplateLocation> listTemplates();
}
