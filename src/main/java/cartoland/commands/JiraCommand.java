package cartoland.commands;

import cartoland.methods.IMaybeMap;
import cartoland.utilities.JsonHandle;
import cartoland.utilities.RegularExpressions;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.MessageEmbed;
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
import java.util.*;
import java.util.regex.Matcher;


/**
 * {@code JiraCommand} is an execution when a user uses /jira command. This class implements {@link ICommand} interface,
 * which is for the commands HashMap in {@link cartoland.events.CommandUsage}. This class doesn't handle sub
 * commands, but call other classes to deal with it.
 *
 * @since 2.0
 * @author Alex Cai
 */
public class JiraCommand implements ICommand, IMaybeMap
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
				.header("Content-Type", "application/json") //送出json
				.POST(HttpRequest.BodyPublishers.ofString(JsonHandle.bugPostAsString(bugID, bugProject))) //送出的內容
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
				.addField("Mojang priority", maybeMapGet(bugInfo.get("customfield_10049"), "value"), true)
				.addField("Affects versions", bugInfo.get("versions") instanceof List<?> versions ? switch (versions.size()) //影響的版本
				{
					case 0 -> ""; //竟然沒有影響到任何版本
					case 1 -> maybeMapGet(versions.getFirst(), "name"); //是單一的版本
					default -> maybeMapGet(versions.getFirst(), "name") + " ~ " + maybeMapGet(versions.getLast(), "name"); //是一個範圍
				} : "", true); //不是清單 那就不知道了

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
						builder.append("- ").append(maybeMapGet(version, "name")).append('\n');
					builder.setLength(builder.length() - 1); //刪掉最後的換行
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

		StringBuilder description = new StringBuilder(); //bug描述
		boolean isInRange = interpretDescription(description, maybeMapGet(bugInfo.get("description"), "content", Collections.emptyList(), List.class)); //解析description
		bugEmbed.appendDescription(isInRange ? description : description.append('…')) //放進description
				.setFooter(switch (bugProject) //縮圖會根據MC、MCPE等等做出改變
				{
					case "MC" -> "Minecraft: Java Edition";
					case "MCPE" -> "Minecraft: Bedrock Edition";
					case "MCD2" -> "Minecraft Dungeons II";
					case "MCL" -> "Minecraft Launcher";
					case "REALMS" -> "Minecraft Realms";
					case "WEB" -> "Mojang Web Experiences & Services";
					case "BDS" -> "Bedrock Dedicated Server";
					default -> bugProject;
				}, "https://mojira.dev/static/projects/" + bugProject + ".png")
				.setTimestamp(timeValue(bugInfo.get("created")));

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

	private final DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.nnnZ"); //2015-09-03T04:30:22.167-0700

	private ZonedDateTime timeValue(Object time)
	{
		try
		{
			return time instanceof CharSequence timeText ? ZonedDateTime.parse(timeText, dateTimeFormatter) : null;
		}
		catch (DateTimeParseException e) //失敗
		{
			return null;
		}
	}

	private static final int DESCRIPTION_LENGTH = MessageEmbed.DESCRIPTION_MAX_LENGTH >> 3;
	private boolean interpretDescription(StringBuilder builder, List<?> content)
	{
		for (Object o : content)
		{
			int builderLength = builder.length();
			if (builderLength >= DESCRIPTION_LENGTH) //字不要太多
				return false;

			String type = maybeMapGet(o, "type"); //有各種type
			if (type.isEmpty()) //是空的 或者 o不是map
				continue; //下一段content

			Map<?, ?> map = (Map<?, ?>) o; //目前這個大括號

			switch (type)
			{
				case "heading": //是標題
					switch (maybeMapGet(map.get("attrs"), "level", 3, Integer.class)) //從attr判斷是幾層標題 失敗就預設h3
					{
						case 1 -> builder.append("# ");
						case 2 -> builder.append("## ");
						default -> builder.append("### "); //用#代表是幾階標題
					}
					if (map.get("content") instanceof List<?> innerContent) //裡面還有content
					{
						if (interpretDescription(builder, innerContent)) //解析後還有空間
							builder.append('\n'); //標題要換行
						else //沒空間了
							return false;
					}
					break;

				case "paragraph": //是內文
					if (map.get("content") instanceof List<?> innerContent) //裡面還有content
					{
						if (interpretDescription(builder, innerContent)) //解析後還有空間
							builder.append('\n'); //內文要換行
						else //沒空間了
							return false;
					}
					break;

				case "text": //是文字
					String text = map.get("text").toString(); //目前這個大括號的文字
					if (map.get("marks") instanceof List<?> marks) //可能會有標記
					{
						if (textMark(builder, text, marks)) //標記處理方法
							break;
						else //太長了
							return false;
					}

					//只是普通的文字
					if (builderLength + text.length() > DESCRIPTION_LENGTH) //字太多了
					{
						builder.append(text, 0, DESCRIPTION_LENGTH - builderLength);
						return false;
					}
					else
						builder.append(text);
					break;

				case "codeBlock": //是程式碼區塊
					builder.append("```").append(maybeMapGet(map.get("attrs"), "language")).append('\n'); //code block語言
					if (map.get("content") instanceof List<?> innerContent) //裡面還有content
					{
						if (interpretDescription(builder, innerContent)) //解析後還有空間
							builder.append("\n```\n");
						else //沒空間了
						{
							builder.append("\n```");
							return false;
						}
					}
					break;

				case "blockquote": //是引言
					builder.append("> ");
					if (map.get("content") instanceof List<?> innerContent) //裡面還有content
						if (!interpretDescription(builder, innerContent))
							return false;
					break;

				case "mention":
				case "emoji":
					builder.append(maybeMapGet(map.get("attrs"), "text")); //:smile:
					break;

				case "inlineCard":
					String url = maybeMapGet(map.get("attrs"), "url"); //https://mojira.atlassian.net/browse/MC-87984
					if (url.startsWith("https://mojira.atlassian.net/browse/"))
					{
						int urlLength = url.length(); //子字串結束index
						builder.append('[').append(url, 36, urlLength).append("](") //"https://mojira.atlassian.net/browse/".length() == 36
							.append("https://mojira.dev/").append(url, 36, urlLength).append(')');
					}
					else //不是bug連結
						builder.append(url); //直接顯示
					break;

				case "hardBreak":
					builder.append('\n');
					break;

				case "orderedList": //有序清單
					if (map.get("content") instanceof List<?> innerContent) //裡面還有content
					{
						int num = 1; //從1開始
						for (Object listItem : innerContent)
						{
							builder.append(num).append(". "); //1. 內文
							num++; //雖然其實不加應該也可以 畢竟是markdown
							if (!interpretDescription(builder, maybeMapGet(listItem, "content", Collections.emptyList(), List.class))) //內文送進去分析
								return false;
						}
					}
					break;

				case "bulletList": //無序清單
					if (map.get("content") instanceof List<?> innerContent) //裡面還有content
					{
						for (Object listItem : innerContent)
						{
							builder.append("- "); //- 內文
							if (!interpretDescription(builder, maybeMapGet(listItem, "content", Collections.emptyList(), List.class))) //內文送進去分析
								return false;
						}
					}
					break;

				case "listItem":
					if (map.get("content") instanceof List<?> innerContent) //裡面還有content
						if (!interpretDescription(builder, innerContent))
							return false;
					break;
			}
		}

		return true; //還有餘裕
	}

	private final Stack<String> prefix = new Stack<>();
	private final Queue<String> suffix = new ArrayDeque<>();
	private boolean textMark(StringBuilder builder, String text, Object mark)
	{
		int builderLength = builder.length();
		boolean isInRange = builderLength + text.length() > DESCRIPTION_LENGTH;
		String truncate = isInRange ? text.substring(0, DESCRIPTION_LENGTH - builderLength) : text;
		switch (maybeMapGet(mark, "type")) //mark裡的type
		{
			case "strong" -> builder.append("**").append(truncate).append("**"); //是粗體
			case "strike" -> builder.append("~~").append(truncate).append("~~"); //是刪除線
			case "code" -> builder.append('`').append(truncate).append('`'); //是小程式碼區塊
			case "link" -> builder.append('[').append(truncate).append("](") //是連結
								.append(maybeMapGet(maybeMapGet(mark, "attrs", Map.of(), Map.class), "href")).append(')');
			default -> builder.append(truncate); //處理不了
		}
		return isInRange;
	}
	private boolean textMark(StringBuilder builder, String text, List<?> marks)
	{
		//也許用遞迴來做會更好看
		//或許需要參數startIndex和endIndex
		int marksCount = marks.size(); //可能有不只一個mark
		if (marksCount == 0)
			return true;

		if (marksCount == 1)
			return textMark(builder, text, marks.getFirst());

		if (marksCount == 2)
		{
			String later; //外面那層的格式
			Object outerMark = marks.getFirst();
			switch (maybeMapGet(outerMark, "type")) //外面那層
			{
				case "strong" -> builder.append(later = "**");//是粗體
				case "strike" -> builder.append(later = "~~"); //是刪除線
				case "code" -> builder.append(later = "`"); //是小程式碼區塊
				case "link" -> //是連結
				{
					builder.append('[');
					later = "](" + maybeMapGet(maybeMapGet(outerMark, "attrs", Map.of(), Map.class), "href") + ')';
				}
				default -> later = "";
			}
			boolean isInRange = textMark(builder, text, marks.getLast()); //裡面那層
			builder.append(later); //最後結束外面那層
			return isInRange;
		}

		//marksCount > 2
		for (Object mark : marks)
		{
			switch (maybeMapGet(mark, "type"))
			{
				case "strong": //是粗體
					prefix.add("**");
					suffix.add("**");
					break;

				case "strike": //是刪除線
					prefix.add("~~");
					suffix.add("~~");
					break;

				case "code": //是小程式碼區塊
					prefix.add("`");
					suffix.add("`");
					break;

				case "link": //是連結
					prefix.add("[");
					suffix.add("](");
					suffix.add(maybeMapGet(maybeMapGet(mark, "attrs", Map.of(), Map.class), "href"));
					suffix.add(")");
					break;
			}
		}

		//組合起來
		while (!prefix.isEmpty())
			builder.append(prefix.pop());

		int builderLength = builder.length();
		boolean isInRange = builderLength + text.length() > DESCRIPTION_LENGTH; //是否沒有太長
		if (isInRange)
			builder.append(text);
		else
			builder.append(text, 0, DESCRIPTION_LENGTH - builderLength);

		while (!suffix.isEmpty())
			builder.append(suffix.poll());

		return isInRange;
	}
}