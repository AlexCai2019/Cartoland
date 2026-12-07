package cartoland.contexts;

import cartoland.methods.IQuotable;
import cartoland.utilities.JsonHandle;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.events.interaction.command.MessageContextInteractionEvent;

public class QuoteContext implements IContext, IQuotable
{
	@Override
	public void contextProcess(MessageContextInteractionEvent event)
	{
		long userID = event.getUser().getIdLong();

		Message message = event.getTarget(); //訊息
		event.replyEmbeds(quoteMessage(message)) //訊息送去quote
			.addComponents(ActionRow.of(Button.link(message.getJumpUrl(), JsonHandle.getString(userID, "quote.jump_message"))))
			.queue();
	}
}