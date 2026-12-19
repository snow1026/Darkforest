package io.github.lumpq.darkforest.enhance.api;

import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;

/** A contribution rendered like a vanilla attribute modifier. */
public record AttributeMod(Attribute attribute, AttributeModifier.Operation operation, double amount) {}
