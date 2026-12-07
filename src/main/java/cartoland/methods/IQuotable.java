package cartoland.methods;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.User;

import java.util.ArrayList;
import java.util.List;

public interface IQuotable
{
	default List<MessageEmbed> quoteMessage(Message message)
	{
		User author = message.getAuthor(); //連結訊息的發送者
		String embedTitle = author.getEffectiveName();
		String authorLink = "https://discord.com/users/" + author.getId(); //發送者連結
		String messageContent = message.getContentRaw(); //訊息原文
		EmbedBuilder messageEmbed = new EmbedBuilder()
				.setTitle(embedTitle, authorLink) //標題是訊息發送者的名字 連結是訊息的連結
				.setAuthor(author.getName(), authorLink, author.getEffectiveAvatarUrl()) //底部是發送者的Discord名稱和頭像
				.appendDescription(messageContent.length() <= MessageEmbed.DESCRIPTION_MAX_LENGTH ? messageContent : messageContent.substring(0, MessageEmbed.DESCRIPTION_MAX_LENGTH)) //訊息的內容
				.setTimestamp(message.getTimeCreated()) //連結訊息的發送時間
				.setFooter(message.getChannel().getName(), message.getGuild().getIconUrl()); //訊息的發送頻道

		List<Message.Attachment> attachments = message.getAttachments(); //訊息的附件

		List<Message.Attachment> images;
		if (attachments.isEmpty() || (images = attachments.stream().filter(Message.Attachment::isImage).toList()).isEmpty()) //沒有任何附件或圖片
			return List.of(messageEmbed.build()); //直接加入並回傳

		//有圖片
		List<MessageEmbed> embeds = new ArrayList<>(); //要被送出的所有embed們
		embeds.add(messageEmbed.setImage(images.getFirst().getUrl()).build()); //第一個要放訊息embed
		for (int i = 1, size = Math.min(images.size(), Message.MAX_EMBED_COUNT); i < size; i++) //剩下的要開新embed, 注意總數不能超過10個
			embeds.add(new EmbedBuilder().setTitle(embedTitle, authorLink).setImage(images.get(i).getUrl()).build());
		return embeds;
	}
}