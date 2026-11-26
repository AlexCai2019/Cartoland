package cartoland.commands;

import cartoland.utilities.JsonHandle;
import cartoland.utilities.RegularExpressions;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.InteractionHook;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;

import java.awt.Color;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;


/**
 * {@code JiraCommand} is an execution when a user uses /jira command. This class implements {@link ICommand} interface,
 * which is for the commands HashMap in {@link cartoland.events.CommandUsage}. This class doesn't handle sub
 * commands, but call other classes to deal with it.
 *
 * @since 2.0
 * @author Alex Cai
 */
public class JiraCommand implements ICommand
{
	private static final int MOJANG_RED = new Color(239, 50, 61, 255).getRGB(); //-1101251
	private static final HttpClient CLIENT = HttpClient.newHttpClient();

	@Override
	public void commandProcess(SlashCommandInteractionEvent event)
	{
		event.deferReply().queue(); //延後回覆
		InteractionHook hook = event.getHook();
		long userID = event.getUser().getIdLong();
		String inputLink = event.getOption("bug_link", "87984", OptionMapping::getAsString);

		String bugID = findBugID(inputLink); //將會變成像"MC-87984"那樣的bug ID
		if (bugID.isEmpty())
		{
			hook.sendMessage(JsonHandle.getString(userID, "jira.invalid_link")).setEphemeral(true).queue();
			return;
		}

		String bugProject = bugID.split("-")[0]; //MC、MCPE等等

		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create("https://bugs.mojang.com/api/jql-search-post"))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(JsonHandle.bugPostAsString(bugID, bugProject)))
				.build();
		HttpResponse<String> response;
		try
		{
			response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
		}
		catch (IOException | InterruptedException e)
		{
			hook.sendMessage(JsonHandle.getString(userID, "jira.invalid_link")).setEphemeral(true).queue();
			return; //失敗就結束
		}

		int statusCode = response.statusCode();
		if (statusCode != 200 && statusCode != 201) //狀態失敗
		{
			hook.sendMessage(JsonHandle.getString(userID, "jira.no_bug", bugID)).setEphemeral(true).queue();
			return;
		}

		Map<String, Object> bugInfo = JsonHandle.getBugInformation(response.body()); //獲取大部分資訊
		String link = "https://mojira.dev/" + bugID;

		EmbedBuilder bugEmbed = new EmbedBuilder()
				.setThumbnail("https://mojira.dev/static/favicon.png")
				.setColor(MOJANG_RED) //左邊的顏色是縮圖的紅色
				.setTitle('[' + bugID + "] " + bugInfo.get("summary"), link); //embed標題是[bug ID]bug標題 點了會連結到jira頁面

		if (bugInfo.isEmpty()) //如果是空的
		{
			hook.sendMessage('<' + link + '>').setEmbeds(bugEmbed.build()).queue();
			return; //直接結束
		}

		//當field被設定為inline時 在電腦版看來 就會是三個排成一列
		String status = maybeMapGet(bugInfo.get("status"), "name");
		bugEmbed.addField("Status", status, true)
				.addField("Resolution", maybeMapGet(bugInfo.get("resolution"), "name", "None"), true)
				.addField("Mojang priority", maybeMapGet(bugInfo.get("customfield_10049"), "value"), true);

		//影響的版本
		String affectsVersions = bugInfo.get("versions") instanceof List<?> versions ? switch (versions.size())
		{
			case 0 -> ""; //竟然沒有影響到任何版本
			case 1 -> maybeMapGet(versions.getFirst(), "name"); //是單一的版本
			default -> maybeMapGet(versions.getFirst(), "name") + '~' + maybeMapGet(versions.getLast(), "name"); //是一個範圍
		} : ""; //不是清單 那就不知道了
		bugEmbed.addField("Affects versions", affectsVersions, true);

		String fixVersionsString;
		if (bugInfo.get("fixVersions") instanceof List<?> fixVersions)
		{
			switch (fixVersions.size())
			{
				case 0:
					fixVersionsString = "None";
					break;
				case 1:
					fixVersionsString = maybeMapGet(fixVersions.getFirst(), "name");
					break;
				default:
					StringBuilder builder = new StringBuilder();
					for (Object version : fixVersions) //所有的修正版本
						builder.append(maybeMapGet(version, "name")).append(',');
					builder.setLength(builder.length() - 1); //刪掉最後的逗號
					fixVersionsString = builder.toString();
					break;
			}
		}
		else
			fixVersionsString = "None";
		bugEmbed.addField("Fix version/s", fixVersionsString, true);

		if ("Resolved".equals(status)) //bug已解決
		{
			ZonedDateTime resolvedTime = timeValue(bugInfo.get("resolutiondate"));
			bugEmbed.addField("Resolved", resolvedTime == null ? "None" : "<t:" + resolvedTime.toEpochSecond() + ":R>", true);
		}
		else
			bugEmbed.addField("", "", true);

		//縮圖會根據MC、MCPE等等做出改變
		bugEmbed.setFooter(bugProject, "https://mojira.dev/static/projects/" + bugProject + ".png").setTimestamp(timeValue(bugInfo.get("created")));

		hook.sendMessage('<' + link + '>').setEmbeds(bugEmbed.build()).queue();
	}

	private String findBugID(String inputLink)
	{
		if (RegularExpressions.BUG_ID_REGEX.matcher(inputLink).matches()) //MC-87984
			return inputLink.toUpperCase(Locale.ROOT); //避免在標題上出現[mc-87984]

		if (RegularExpressions.BUG_NUMBER_REGEX.matcher(inputLink).matches()) //87984
			return "MC-" + inputLink;

		//https://stackoverflow.com/questions/4662215/how-to-extract-a-substring-using-regex
		Matcher oldMatcher = RegularExpressions.JIRA_OLD_LINK_REGEX.matcher(inputLink);
		if (oldMatcher.find()) //https://bugs.mojang.com/browse/MC-87984
			return oldMatcher.group(1).toUpperCase(Locale.ROOT); //避免在標題上出現[mc-87984]

		Matcher browseMatcher = RegularExpressions.JIRA_BROWSE_LINK_REGEX.matcher(inputLink);
		if (browseMatcher.find()) //https://bugs.mojang.com/browse/MC/issues/MC-87984
			return browseMatcher.group(3).toUpperCase(Locale.ROOT);

		Matcher projectMatcher = RegularExpressions.JIRA_PROJECT_LINK_REGEX.matcher(inputLink);
		if (projectMatcher.find()) //https://bugs.mojang.com/projects/MC/issues/MC-87984
			return projectMatcher.group(2).toUpperCase(Locale.ROOT); //避免在標題上出現[mc-87984]

		Matcher misodeMather = RegularExpressions.JIRA_MISODE_REGEX.matcher(inputLink);
		if (misodeMather.find()) //https://mojira.dev/MC-87984
			return misodeMather.group(1).toUpperCase(Locale.ROOT);

		return "";
	}

	private String maybeMapGet(Object maybeMap, String key, String fallback)
	{
		return maybeMap instanceof Map<?,?> map && map.get(key) instanceof CharSequence cs ? cs.toString() : fallback;
	}

	private String maybeMapGet(Object maybeMap, String key)
	{
		return maybeMapGet(maybeMap, key, "");
	}

	//2015-09-03T13:30:22+0200
	private final DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ"); //1970-01-01T00:00:00+0000

	private ZonedDateTime timeValue(Object time)
	{
		String timeString = time instanceof String s ? s : "1970-01-01T00:00:00+0000";
		//取得<time>裡的datetime後 透過Formatter轉換為ZonedDateTime物件 再透過toEpochSecond()方法轉換為unix時間
		try
		{
			return ZonedDateTime.parse(timeString, dateTimeFormatter);
		}
		catch (DateTimeParseException e)
		{
			return null;
		}
	}
}