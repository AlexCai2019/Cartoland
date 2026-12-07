package cartoland.commands;

import cartoland.utilities.Algorithm;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;

import java.time.OffsetDateTime;
import java.util.Random;

public class RollCommand extends HasSubcommands
{
	public static final String MEMBER = "member";
	public static final String NUMBER = "number";

	public RollCommand()
	{
		super(2);
		subcommands.put(MEMBER, new MemberSubcommand());
		subcommands.put(NUMBER, event ->
		{
			int minimum = event.getOption("minimum", 0, OptionMapping::getAsInt); //範圍的下界
			int maximum = event.getOption("maximum", 0, OptionMapping::getAsInt); //範圍的上界

			if (minimum > maximum)
				event.reply("Minimum mustn't larger than maximum!").setEphemeral(true).queue();
			else
				event.reply(Integer.toString(new Random().nextInt(minimum, Algorithm.safeAdd(maximum, 1)))).queue();
		});
	}

	private static class MemberSubcommand implements ICommand
	{
		@Override
		public void commandProcess(SlashCommandInteractionEvent event)
		{
			Guild guild = event.getGuild(); //伺服器
			if (guild == null) //找不到伺服器 說明是私訊
			{
				event.reply("This command is guild only!").queue();
				return; //結束
			}

			event.deferReply().queue(); //使用deferReply 避免超過3秒限制

			Role targetRole = event.getOption("role", guild.getPublicRole(), OptionMapping::getAsRole); //目標身分組 沒有就預設everyone

			guild.findMembersWithRoles(targetRole)
				.onSuccess(members ->
				{
					Member member = Algorithm.randomElement(members);
					String memberIDString = member.getId(); //成員ID 字串型態
					String memberName = member.getEffectiveName();
					String memberAvatar = member.getEffectiveAvatarUrl();
					event.getHook()
							.sendMessage(memberName + '(' + member.getUser().getName() + ')')
							.setEmbeds(new EmbedBuilder()
									.setTitle("抽取結果")
									.appendDescription("<@")
									.appendDescription(memberIDString) //注意此處的userIDString是字串 與慣例的long不同
									.appendDescription(">")
									.setAuthor(memberName, "https://discord.com/users/" + memberIDString, memberAvatar)
									.setTimestamp(OffsetDateTime.now())
									.setFooter(memberIDString, memberAvatar) //注意此處的userIDString是字串 與慣例的long不同
									.build())
							.queue();
				})
				.onError(throwable -> event.getHook().sendMessage(throwable.toString()).queue());
		}
	}
}