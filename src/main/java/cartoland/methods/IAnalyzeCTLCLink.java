package cartoland.methods;

import cartoland.utilities.IDs;
import cartoland.utilities.RegularExpressions;
import cartoland.utilities.ReturnResult;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.exceptions.ErrorHandler;
import net.dv8tion.jda.api.interactions.callbacks.IReplyCallback;
import net.dv8tion.jda.api.requests.ErrorResponse;

import java.util.regex.Matcher;

public interface IAnalyzeCTLCLink
{
	String INVALID_LINK = "invalid_link";
	String NO_GUILD = "no_guild";
	String NO_CHANNEL = "no_channel";
	String NO_MESSAGE = "no_message";

	default void analyze(IReplyCallback event, String link)
	{
		//分析連結字串 獲得訊息
		//建議不要override這個方法 你會搞砸它然後害綠村民死翹翹

		Matcher ordinaryLink = RegularExpressions.CARTOLAND_MESSAGE_LINK_REGEX.matcher(link); //普通的Discord連結
		Matcher canaryLink = RegularExpressions.CANARY_MESSAGE_LINK_REGEX.matcher(link); //Canary連結
		Matcher successMatcher;
		if (ordinaryLink.find()) //必須是有效的創聯訊息連結
			successMatcher = ordinaryLink;
		else if (canaryLink.find())
			successMatcher = canaryLink;
		else
		{
			afterAnalyze(event, link, ReturnResult.fail(INVALID_LINK)); //連結不通過regex
			return;
		}

		//從創聯中取得頻道
		Guild guild = event.getGuild();
		Guild cartoland = guild != null && guild.getIdLong() == IDs.CARTOLAND_SERVER_ID ? guild : event.getJDA().getGuildById(IDs.CARTOLAND_SERVER_ID);
		if (cartoland == null) //找不到創聯
		{
			afterAnalyze(event, link, ReturnResult.fail(NO_GUILD));
			return;
		}

		//獲取頻道和訊息的ID
		String channelAndID = successMatcher.group(1);
		int slashIndex = channelAndID.indexOf('/');
		if (slashIndex == -1)
		{
			afterAnalyze(event, link, ReturnResult.fail(NO_CHANNEL));
			return;
		}
		//舉例 https://discord.com/channels/886936474723950603/886936474723950611/891666028986253322
		//channelAndID.substring(0, slashIndex) = "886936474723950611";
		//channelAndID.substring(slashIndex + 1) = "891666028986253322";

		//獲取訊息內的頻道 注意ID是String 與慣例的long不同
		GuildMessageChannel linkChannel = cartoland.getChannelById(GuildMessageChannel.class, channelAndID.substring(0, slashIndex));
		if (linkChannel == null) //找不到訊息內的頻道
		{
			afterAnalyze(event, link, ReturnResult.fail(NO_CHANNEL));
			return;
		}

		//從頻道中取得訊息 注意ID是String 與慣例的long不同
		linkChannel.retrieveMessageById(channelAndID.substring(slashIndex + 1))
				.queue(message -> afterAnalyze(event, link, ReturnResult.success(message)),
						new ErrorHandler().handle(ErrorResponse.UNKNOWN_MESSAGE, e -> afterAnalyze(event, link, ReturnResult.fail(NO_MESSAGE))));
	}

	void afterAnalyze(IReplyCallback event, String link, ReturnResult<Message> result);
}