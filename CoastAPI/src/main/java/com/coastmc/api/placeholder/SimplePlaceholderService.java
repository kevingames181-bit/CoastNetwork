package com.coastmc.api.placeholder;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * %key% template expansion. Context values win, then providers in registration
 * order. Unknown keys are left untouched so config mistakes stay visible.
 * Resolvers are expected to be cheap; platform implementations cache player data.
 */
public final class SimplePlaceholderService implements PlaceholderService {
    private static final Pattern KEY = Pattern.compile("%([a-zA-Z0-9_.-]+)%");
    private final List<PlaceholderProvider> providers = new CopyOnWriteArrayList<>();

    @Override public void registerProvider(PlaceholderProvider provider) {
        if (provider != null) providers.add(provider);
    }

    @Override
    public String resolve(String template, PlaceholderContext context) {
        if (template == null || template.isEmpty() || !template.contains("%")) return template == null ? "" : template;
        Matcher matcher = KEY.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1).toLowerCase(Locale.ROOT);
            String replacement = context == null ? null : context.get(key);
            if (replacement == null) {
                for (PlaceholderProvider provider : providers) {
                    try { replacement = provider.resolve(key, context); }
                    catch (Exception ignored) { replacement = null; }
                    if (replacement != null) break;
                }
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement == null ? matcher.group() : replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
