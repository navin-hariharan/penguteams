package dev.penguteams.core.integration.permissions;

import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Permission nodes for every command of the mod. Each command word gets a node named after its path:
 * {@code /penguteams claims admin allowance} is {@code penguteams.command.claims.admin.allowance}; short forms use the
 * node of their long form ({@code /claimsell} is {@code penguteams.command.claims.claimsell}).
 * <ul>
 *     <li>A node set to <b>false</b> (LuckPerms) takes the command away, from ops too.</li>
 *     <li>A node set to <b>true</b> gives an operator-only command to a player who isn't an operator.</li>
 *     <li>Not set: the default applies (operator commands need op level 2, everything else is for everyone, still
 *     subject to the command's own rules such as "officers only").</li>
 * </ul>
 * {@code penguteams.admin} lets a player act as an operator inside the mod's commands (edit any claim, name another
 * team, and so on) without being a server operator.
 */
public final class CommandPerms {
    public static final String PREFIX = "penguteams.command.";
    public static final String ADMIN_NODE = "penguteams.admin";
    /** Every node handed out, with its default, for {@code /penguteams permissions} and the docs. */
    private static final TreeMap<String, String> KNOWN = new TreeMap<>();

    private CommandPerms() {
    }

    /** Marks an operator-only command: the permission node decides when set, else op level {@code level}. */
    public record OpRequirement(int level) implements Predicate<CommandSourceStack> {
        @Override
        public boolean test(CommandSourceStack s) {
            return s.hasPermission(level) || s.getServer() != null && s.getServer().isSingleplayer() && s.isPlayer();
        }
    }

    public static Predicate<CommandSourceStack> op() {
        return new OpRequirement(2);
    }

    @Nullable
    private static Boolean value(CommandSourceStack s, String node) {
        if (s.getEntity() instanceof ServerPlayer p) {
            return PermissionHelper.getInstance().getProvider().getPermissionValue(p, node);
        }
        return null; // console, command blocks, functions: vanilla op levels only
    }

    /** True for operators and for players with {@code penguteams.admin}; false when that node is set to false. */
    public static boolean isAdmin(CommandSourceStack s) {
        Boolean v = value(s, ADMIN_NODE);
        return v != null ? v : s.hasPermission(2);
    }

    public static boolean isAdmin(ServerPlayer p) {
        Boolean v = PermissionHelper.getInstance().getProvider().getPermissionValue(p, ADMIN_NODE);
        return v != null ? v : p.hasPermissions(2);
    }

    /** Requirement of one command word: its node when set, else its own requirement. */
    private static Predicate<CommandSourceStack> wrap(String node, Predicate<CommandSourceStack> own, boolean underOp) {
        synchronized (KNOWN) {
            KNOWN.putIfAbsent(node, own instanceof OpRequirement || underOp ? "op" : "everyone");
        }
        if (own instanceof OpRequirement) {
            return s -> {
                Boolean v = value(s, node);
                return v != null ? v : own.test(s);
            };
        }
        return s -> !Boolean.FALSE.equals(value(s, node)) && own.test(s);
    }

    /**
     * Returns a copy of {@code builder} in which every command word checks its permission node. {@code base} is the
     * node path of the builder itself, e.g. {@code "claims"} for {@code /penguteams claims}.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> apply(LiteralArgumentBuilder<CommandSourceStack> builder, String base) {
        String node = PREFIX + clean(base);
        LiteralArgumentBuilder<CommandSourceStack> out = LiteralArgumentBuilder.<CommandSourceStack>literal(builder.getLiteral())
                .requires(wrap(node, builder.getRequirement(), false));
        copyRest(builder, out);
        boolean op = builder.getRequirement() instanceof OpRequirement;
        for (CommandNode<CommandSourceStack> child : builder.getArguments()) {
            out.then(copy(child, node, op));
        }
        return out;
    }

    /** {@code underOp}: an ancestor is op-only, so this word is too in practice (reached only through it). */
    private static ArgumentBuilder<CommandSourceStack, ?> copy(CommandNode<CommandSourceStack> n, String parentNode, boolean underOp) {
        ArgumentBuilder<CommandSourceStack, ?> b;
        String node = parentNode;
        if (n instanceof LiteralCommandNode<CommandSourceStack> lit) {
            node = parentNode + "." + clean(lit.getLiteral());
            b = LiteralArgumentBuilder.<CommandSourceStack>literal(lit.getLiteral()).requires(wrap(node, n.getRequirement(), underOp));
        } else if (n instanceof ArgumentCommandNode<CommandSourceStack, ?> arg) {
            RequiredArgumentBuilder<CommandSourceStack, ?> r = RequiredArgumentBuilder.argument(arg.getName(), arg.getType());
            if (arg.getCustomSuggestions() != null) {
                r.suggests(arg.getCustomSuggestions());
            }
            // arguments belong to the command word before them; an op-only argument still needs op (or the node)
            r.requires(n.getRequirement() instanceof OpRequirement ? wrap(node, n.getRequirement(), underOp) : n.getRequirement());
            b = r;
        } else {
            throw new IllegalStateException("unexpected command node " + n);
        }
        if (n.getCommand() != null) {
            b.executes(n.getCommand());
        }
        if (n.getRedirect() != null) {
            b.forward(n.getRedirect(), n.getRedirectModifier(), n.isFork());
        }
        boolean op = underOp || n.getRequirement() instanceof OpRequirement;
        for (CommandNode<CommandSourceStack> child : n.getChildren()) {
            b.then(copy(child, node, op));
        }
        return b;
    }

    private static void copyRest(LiteralArgumentBuilder<CommandSourceStack> from, LiteralArgumentBuilder<CommandSourceStack> to) {
        if (from.getCommand() != null) {
            to.executes(from.getCommand());
        }
        if (from.getRedirect() != null) {
            to.forward(from.getRedirect(), from.getRedirectModifier(), from.isFork());
        }
    }

    private static String clean(String s) {
        return s.trim().toLowerCase(Locale.ROOT).replace(' ', '.').replace('-', '_');
    }

    /** Every node known so far ("node" -> "everyone" / "op"). */
    public static java.util.Map<String, String> known() {
        synchronized (KNOWN) {
            return Collections.unmodifiableMap(new TreeMap<>(KNOWN));
        }
    }

    public static Set<String> knownNodes() {
        return known().keySet();
    }
}
