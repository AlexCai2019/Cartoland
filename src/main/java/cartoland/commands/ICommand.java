package cartoland.commands;

import cartoland.mini_games.MiniGame;
import cartoland.utilities.JsonHandle;
import cartoland.utilities.TimerHandle;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.utils.FileUpload;

import java.util.HashMap;
import java.util.Map;

/**
 * {@code ICommand} is an interface that can be implemented with the actual execution of a slash command. This was
 * used being a value of a {@code HashMap} in {@link cartoland.events.CommandUsage}, which mostly lambdas to
 * implement this interface.
 *
 * @since 1.3
 * @author Alex Cai
 */
public interface ICommand
{
	String INVITE = "invite";
	String HELP = "help";
	String CMD = "cmd";
	String MCC = "mcc";
	String COMMAND = "command";
	String FAQ = "faq";
	String QUESTION = "question";
	String DTP = "dtp";
	String DATAPACK = "datapack";
	String JIRA = "jira";
	String BUG = "bug";
	String TOOL = "tool";
	String LANG = "lang";
	String LANGUAGE = "language";
	String QUOTE = "quote";
	String YOUTUBER = "youtuber";
	String INTRODUCE = "introduce";
	String BIRTHDAY = "birthday";
	String ROLL = "roll";
	String MEGUMIN = "megumin";
	String SHUTDOWN = "shutdown";
	String RELOAD = "reload";
	String MUTE = "mute";
	String TEMP_BAN = "temp_ban";
	String CLEAR_MESSAGE = "clear_message";
	String SLOW_MODE = "slow_mode";
	String SCHEDULE = "schedule";
	String ONE_A_TWO_B = "one_a_two_b";
	String LOTTERY = "lottery";
	String TRANSFER = "transfer";
	String TIC_TAC_TOE = "tic_tac_toe";
	String CONNECT_FOUR = "connect_four";
	String LIGHT_OUT = "light_out";

	/**
	 * The execution of a slash command.
	 *
	 * @param event The event that carries information of the user and the command.
	 * @since 1.3
	 * @author Alex Cai
	 */
	void commandProcess(SlashCommandInteractionEvent event); //指令
}

/**
 * {@code HasSubcommands} is a class that helps commands that have subcommands to handle with subcommands.
 * This class implements {@link ICommand} interface, which make all the subclasses doesn't need to implement
 * {@link #commandProcess(SlashCommandInteractionEvent)} method. Notice that some commands which only
 * have 2 subcommands don't extend this class, this is because they can use a single {@link String#equals} to
 * choose subcommand handle class.
 *
 * @since 2.1
 * @author Alex Cai
 */
class HasSubcommands implements ICommand
{
	protected final Map<String, ICommand> subcommands; //子指令們

	protected HasSubcommands(int subcommandsCount)
	{
		subcommands = HashMap.newHashMap(subcommandsCount);
	}

	/**
	 * The execution of the main command, used for get execution object from {@link #subcommands} through
	 * the name of the subcommand. This should not be overridden.
	 *
	 * @param event The event that carries information of the user and the command.
	 * @since 2.1
	 * @author Alex Cai
	 */
	@Override
	public void commandProcess(SlashCommandInteractionEvent event)
	{
		subcommands.getOrDefault(event.getSubcommandName(), e -> {}).commandProcess(event); //透過HashMap選擇子指令
	}
}

abstract class GameSubcommand implements ICommand
{
	protected final MiniGame.MiniGameMap games; //玩家們 : 他們正在玩的小遊戲

	protected GameSubcommand(MiniGame.MiniGameMap games)
	{
		this.games = games;
	}
}

abstract class StartGameSubcommand extends GameSubcommand
{
	protected StartGameSubcommand(MiniGame.MiniGameMap games)
	{
		super(games);
	}

	@Override
	public void commandProcess(SlashCommandInteractionEvent event)
	{
		long userID = event.getUser().getIdLong();
		MiniGame playing = games.get(userID);
		if (playing != null) //已經有在玩遊戲
		{
			event.reply(JsonHandle.getString(userID, "mini_game.playing_another_game", JsonHandle.getString(userID, playing + ".name")))
					.setEphemeral(true)
					.queue();
			return;
		}

		//沒在玩遊戲 開始遊戲
		MiniGame newGame = getNewGame(event);
		event.reply(JsonHandle.getString(userID, newGame + ".start", newGame.getCurrent())).queue(); //用format 這樣1A2B可以省略
		games.put(userID, newGame); //紀錄正在玩的遊戲
	}

	abstract protected MiniGame getNewGame(SlashCommandInteractionEvent event);
}

abstract class PlayGameSubcommand extends GameSubcommand
{
	protected PlayGameSubcommand(MiniGame.MiniGameMap games)
	{
		super(games);
	}

	protected void gameOver(SlashCommandInteractionEvent event, String replyMessage)
	{
		event.deferReply().queue(); //處理檔案恐怕需要時間
		User user = event.getUser();
		MiniGame game = games.remove(user.getIdLong()); //從小遊戲們當中移除玩家
		int[] time = TimerHandle.getTime(); // { hour,minute,second }

		event.getHook()
			.sendMessage(replyMessage) //回覆訊息
			.addFiles(FileUpload.fromData(game.getRecord().getBytes(), //附上紀錄
					user.getEffectiveName() + '_' + TimerHandle.getDateString() + '_' + String.format("%02d%02d%02d", time[0], time[1], time[2]) + ".txt"))
			.queue(); //傳送最終結果並上傳紀錄
	}
}

abstract class ShowGameBoardSubcommand extends PlayGameSubcommand
{
	private final String gameCommandFormat;

	protected ShowGameBoardSubcommand(MiniGame.MiniGameMap games, String formattedCommand)
	{
		super(games);
		gameCommandFormat = formattedCommand;
	}

	@Override
	public void commandProcess(SlashCommandInteractionEvent event)
	{
		long userID = event.getUser().getIdLong();
		MiniGame playing = games.get(userID);

		if (playing == null) //沒有在玩遊戲 但還是使用了/mini_game board
			event.reply(JsonHandle.getString(userID, "mini_game.not_playing", gameCommandFormat)).setEphemeral(true).queue();
		else //已經有在玩遊戲
			event.reply(isGame(playing) ? //是在玩指定的遊戲
					playing.getCurrent() :
					JsonHandle.getString(userID, "mini_game.playing_another_game", JsonHandle.getString(userID, playing + ".name")))
				.setEphemeral(true).queue();
	}

	abstract protected boolean isGame(MiniGame playing);
}