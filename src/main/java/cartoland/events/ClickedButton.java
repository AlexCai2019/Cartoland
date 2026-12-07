package cartoland.events;

import cartoland.buttons.*;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

import static cartoland.buttons.IButton.*;

/**
 * {@code ReceiveModal} is a listener that triggers when a user interact with a button. This class was registered in
 * {@link cartoland.Cartoland#main(String[])}, with the build of JDA.
 *
 * @since 2.0
 * @author Alex Cai
 */
public class ClickedButton extends ListenerAdapter
{
	private static final Logger logger = LoggerFactory.getLogger(ClickedButton.class);

	private final Map<String, IButton> buttons = HashMap.newHashMap(4);

	public ClickedButton()
	{
		buttons.put(ARCHIVE_THREAD, new ArchiveThreadButton());
		buttons.put(DELETE_THREAD, event -> event.reply("This feature is no longer supported.").setEphemeral(true).queue());
		buttons.put(RENAME_THREAD, new RenameThreadButton());
		buttons.put(CHANGE_PAGE, new ChangePageButton());
	}

	@Override
	public void onButtonInteraction(ButtonInteractionEvent event)
	{
		String componentName = event.getComponentId(); //按鈕名稱
		String buttonID = componentName.startsWith(CHANGE_PAGE) ? componentName.substring(0, CHANGE_PAGE_LENGTH) : componentName; //change_page1、change_page2
		buttons.get(buttonID).buttonProcess(event); //處理按鈕

		User user = event.getUser();
		logger.info("{}({}) [{}]", user.getName(), user.getId(), componentName);
	}
}