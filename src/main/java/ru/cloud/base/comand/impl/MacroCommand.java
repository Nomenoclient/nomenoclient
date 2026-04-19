package ru.cloud.base.comand.impl;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.command.CommandSource;
import ru.cloud.Zenith;
import ru.cloud.base.comand.api.CommandAbstract;
import ru.cloud.base.comand.impl.args.KeyArgumentType;
import ru.cloud.base.comand.impl.args.CommandArgumentType;
import ru.cloud.base.macro.Macro;
import ru.cloud.utility.game.other.MessageUtil;

import static com.mojang.brigadier.Command.SINGLE_SUCCESS;
import static com.mojang.brigadier.arguments.StringArgumentType.word;
import static com.mojang.brigadier.arguments.StringArgumentType.getString;

public class MacroCommand extends CommandAbstract {

    public MacroCommand() {
        super("macro");
    }

    @Override
    public void execute(LiteralArgumentBuilder<CommandSource> builder) {

        // .macro add <name> <key> <текст или /команда>
        builder.then(literal("add")
            .then(arg("name", word())
            .then(arg("key", KeyArgumentType.create())
            .then(arg("message", CommandArgumentType.create())
            .executes(context -> {
                String name    = getString(context, "name");
                int    keyCode = context.getArgument("key", Integer.class);
                String message = context.getArgument("message", String.class);

                Zenith.getInstance().getMacroManager().addMacro(name, keyCode, message);

                String keyName = KeyArgumentType.keyName(keyCode);
                MessageUtil.displayMessage(MessageUtil.LogLevel.INFO,
                    "§aМакрос §f" + name + " §aсоздан: §f[" + keyName + "] §7-> §f" + message);
                return SINGLE_SUCCESS;
            })))));

        // .macro remove <name>
        builder.then(literal("remove")
            .then(arg("name", word())
            .executes(context -> {
                String name = getString(context, "name");
                boolean ok = Zenith.getInstance().getMacroManager().removeMacro(name);
                if (ok) {
                    MessageUtil.displayMessage(MessageUtil.LogLevel.INFO, "§7Макрос §f" + name + " §7удалён");
                } else {
                    MessageUtil.displayMessage(MessageUtil.LogLevel.ERROR, "Макрос не найден: " + name);
                }
                return SINGLE_SUCCESS;
            })));

        // .macro list
        builder.then(literal("list").executes(context -> {
            var macros = Zenith.getInstance().getMacroManager().getMacros();
            if (macros.isEmpty()) {
                MessageUtil.displayMessage(MessageUtil.LogLevel.INFO, "§7Нет макросов");
                return SINGLE_SUCCESS;
            }
            MessageUtil.displayMessage(MessageUtil.LogLevel.INFO, "§6Макросы:");
            for (Macro m : macros) {
                String keyName = KeyArgumentType.keyName(m.getKeyCode());
                MessageUtil.displayMessage(MessageUtil.LogLevel.INFO,
                    "  §f" + m.getName() + " §7[" + keyName + "] §7-> §f" + m.getMessage());
            }
            return SINGLE_SUCCESS;
        }));

        // .macro help
        builder.then(literal("help").executes(context -> {
            MessageUtil.displayMessage(MessageUtil.LogLevel.INFO, "§6Использование макросов:");
            MessageUtil.displayMessage(MessageUtil.LogLevel.INFO, "§e.macro add <название> <клавиша> <текст или /команда>");
            MessageUtil.displayMessage(MessageUtil.LogLevel.INFO, "§e.macro remove <название>");
            MessageUtil.displayMessage(MessageUtil.LogLevel.INFO, "§e.macro list");
            MessageUtil.displayMessage(MessageUtil.LogLevel.INFO, "§7Примеры:");
            MessageUtil.displayMessage(MessageUtil.LogLevel.INFO, "§e.macro add home H /home 1 §7- команда");
            MessageUtil.displayMessage(MessageUtil.LogLevel.INFO, "§e.macro add gg G gg wp §7- просто текст в чат");
            return SINGLE_SUCCESS;
        }));
    }
}
