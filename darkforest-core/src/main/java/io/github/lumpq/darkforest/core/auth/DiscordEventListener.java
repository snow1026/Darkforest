package io.github.lumpq.darkforest.core.auth;

import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.jspecify.annotations.NonNull;

/** Dispatches JDA events to the Discord feature services. */
final class DiscordEventListener extends ListenerAdapter {
    private final AuthSettings settings;
    private final DiscordCommandRegistrar commandRegistrar;
    private final DiscordAuthCommands authCommands;
    private final DiscordCommandRouter commandRouter;
    private final EvaluationService evaluationService;
    private final Runnable ready;
    private final DiscordCouncil council;

    DiscordEventListener(AuthSettings settings, DiscordCommandRegistrar commandRegistrar,
                         DiscordAuthCommands authCommands, DiscordCommandRouter commandRouter,
                         EvaluationService evaluationService, DiscordCouncil council, Runnable ready) {
        this.council = council;
        this.settings = settings;
        this.commandRegistrar = commandRegistrar;
        this.authCommands = authCommands;
        this.commandRouter = commandRouter;
        this.evaluationService = evaluationService;
        this.ready = ready;
    }

    @Override
    public void onReady(ReadyEvent event) {
        commandRegistrar.register(event.getJDA());
        evaluationService.restore(event.getJDA().getGuildById(settings.guildId()));
        ready.run();
    }

    @Override
    public void onSlashCommandInteraction(@NonNull SlashCommandInteractionEvent event) {
        if (event.getGuild() == null || !event.getGuild().getId().equals(settings.guildId())) return;
        if (event.getName().equals(settings.evaluation().commandName())) {
            evaluationService.handleStart(event);
        } else if (event.getName().equals(settings.evaluation().cancelCommandName())) {
            evaluationService.handleCancel(event);
        } else if (settings.slash() && event.getName().equals(commandRouter.root())) {
            commandRouter.handleFamilySlash(event);
        } else if (settings.slash() && council.enabled() && event.getName().equals(council.command())) {
            council.slash(event);
        } else if (settings.slash()) {
            authCommands.handleSlash(event);
        }
    }

    @Override
    public void onButtonInteraction(@NonNull ButtonInteractionEvent event) {
        if (event.getGuild() == null || !event.getGuild().getId().equals(settings.guildId()) || !council.button(event)) evaluationService.handleButton(event);
    }

    @Override
    public void onMessageReceived(@NonNull MessageReceivedEvent event) {
        if (settings.slash() || !event.isFromGuild() || event.getAuthor().isBot()
                || !event.getGuild().getId().equals(settings.guildId())) return;
        String raw = event.getMessage().getContentRaw().trim();
        if (!raw.startsWith(settings.prefix())) return;
        String[] parts = raw.substring(settings.prefix().length()).trim().split("\\s+");
        if (parts.length > 0) {
            String command = parts[0];
            boolean evaluationCommand = command.equalsIgnoreCase(settings.evaluation().commandName());
            boolean cancelCommand = command.equalsIgnoreCase(settings.evaluation().cancelCommandName());
            boolean evaluationAction = command.equalsIgnoreCase("evaluation") && parts.length > 1
                    && (parts[1].equalsIgnoreCase("start") || parts[1].equalsIgnoreCase("cancel"));
            if (evaluationCommand || cancelCommand || evaluationAction) {
                boolean cancel = cancelCommand || (evaluationAction && parts[1].equalsIgnoreCase("cancel"));
                evaluationService.handleMessage(event, cancel);
                return;
            }
        }
        if (parts.length > 0 && (parts[0].equalsIgnoreCase(commandRouter.root()))) {
            commandRouter.handleFamilyMessage(event, parts);
            return;
        }
        if (parts.length > 0 && council.enabled() && parts[0].equalsIgnoreCase(council.command())) {
            council.message(event, parts);
            return;
        }
        if (parts.length > 0) authCommands.handleMessage(event, parts);
    }
}
