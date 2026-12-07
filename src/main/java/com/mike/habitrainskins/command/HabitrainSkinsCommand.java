package com.mike.habitrainskins.command;

import com.mike.habitrainskins.HabitrainSkinsRegistry;
import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Locale;

/**
 * 只读调试指令 {@code /habitrain_skins}：查询皮肤注册表。
 *
 * <pre>
 * /habitrain_skins list                 列出所有通过皮肤 API 注册的皮肤
 * /habitrain_skins stats                打印 API 版本与数量
 * /habitrain_skins own                  列出本模组的皮肤及其模型解析结果
 * /habitrain_skins model &lt;type&gt; &lt;id&gt; [in_hand]
 *                                   打印某个皮肤解析出的模型 ID
 * </pre>
 *
 * <p>「玩家皮肤解锁 / 撤销」不属于皮肤注册 API，请使用依赖模组提供的管理指令：</p>
 * <pre>
 * /hlt skins                                       查看已注册皮肤总数
 * /hlt skins reregister                            重放所有 API 皮肤入口点
 * /hlt skins unlock &lt;玩家&gt; &lt;类型&gt; &lt;皮肤ID&gt;   给玩家解锁皮肤
 * /hlt skins lock   &lt;玩家&gt; &lt;类型&gt; &lt;皮肤ID&gt;   撤销玩家皮肤解锁
 * </pre>
 * <p>（{@code /habitrain_lottery} 是 {@code /hlt} 的全名写法，两者等价；
 * 这些指令默认需要 OP 等级 2。）</p>
 */
public final class HabitrainSkinsCommand {

    private HabitrainSkinsCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("habitrain_skins")
                        .then(Commands.literal("list").executes(HabitrainSkinsCommand::list))
                        .then(Commands.literal("stats").executes(HabitrainSkinsCommand::stats))
                        .then(Commands.literal("own").executes(HabitrainSkinsCommand::own))
                        .then(Commands.literal("model")
                                .then(Commands.argument("type", StringArgumentType.word())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                knownTypes(), builder))
                                        .then(Commands.argument("id", StringArgumentType.word())
                                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                        knownIds(StringArgumentType.getString(ctx, "type")), builder))
                                                .executes(ctx -> printModel(ctx, false))
                                                .then(Commands.literal("in_hand")
                                                        .executes(ctx -> printModel(ctx, true))))))));
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        List<String> lines = HabitrainSkinsRegistry.describeApiSkins();
        if (lines.isEmpty()) {
            reply(ctx, "皮肤 API 目前没有任何注册（大概率是 habitrain_lottery 未安装或版本过低）");
            return 0;
        }
        StringBuilder message = new StringBuilder("皮肤 API 注册表（共 ").append(lines.size()).append(" 条）：");
        for (String line : lines) {
            message.append("\n  ").append(line);
        }
        reply(ctx, message.toString());
        return lines.size();
    }

    private static int stats(CommandContext<CommandSourceStack> ctx) {
        reply(ctx, HabitrainSkinsRegistry.stats());
        return 1;
    }

    private static int own(CommandContext<CommandSourceStack> ctx) {
        List<SkinDefinition> own = HabitrainSkinsRegistry.ownDefinitions();
        if (own.isEmpty()) {
            reply(ctx, "本模组尚未注册任何皮肤");
            return 0;
        }
        StringBuilder message = new StringBuilder("本模组已注册皮肤（共 ").append(own.size()).append(" 条）：");
        for (SkinDefinition definition : own) {
            message.append("\n  ").append(definition.type()).append('/').append(definition.id())
                    .append(" -> 模型 ").append(definition.model(false))
                    .append(" | 手持模型 ").append(definition.model(true));
        }
        reply(ctx, message.toString());
        return own.size();
    }

    private static int printModel(CommandContext<CommandSourceStack> ctx, boolean inHand) {
        String type = StringArgumentType.getString(ctx, "type");
        String id = StringArgumentType.getString(ctx, "id");
        var model = HabitrainSkinsRegistry.resolveModel(type, id, inHand);
        if (model.isEmpty()) {
            reply(ctx, "未找到通过 API 注册的皮肤：" + type + "/" + id);
            return 0;
        }
        ResourceLocation location = model.get();
        reply(ctx, "%s/%s%s 的模型 = %s".formatted(type, id, inHand ? "（手持）" : "", location));
        return 1;
    }

    private static List<String> knownTypes() {
        return HabiSkinApi.registrations().stream().map(SkinDefinition::type).distinct().sorted().toList();
    }

    private static List<String> knownIds(String type) {
        String normalized = normalize(type);
        return HabiSkinApi.registrations().stream()
                .filter(definition -> definition.type().equals(normalized))
                .map(SkinDefinition::id)
                .sorted()
                .toList();
    }

    /** 与 API 相同的规范化思路：小写、去命名空间、gun → revolver。 */
    private static String normalize(String type) {
        String value = type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
        int colon = value.indexOf(':');
        if (colon >= 0 && colon < value.length() - 1) {
            value = value.substring(colon + 1);
        }
        return "gun".equals(value) ? "revolver" : value;
    }

    private static void reply(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
    }
}
