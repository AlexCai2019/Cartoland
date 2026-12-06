package cartoland.commands;

import cartoland.mini_games.LightOutGame;
import cartoland.mini_games.MiniGame;
import cartoland.utilities.JsonHandle;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;

public class LightOutCommand extends HasSubcommands
{
	public static final String START = "start";
	public static final String FLIP = "flip";
	public static final String BOARD = "board";
	public static final String GIVE_UP = "give_up";

	public LightOutCommand(MiniGame.MiniGameMap games)
	{
		super(4);

		subcommands.put(START, new StartGameSubcommand(games)
		{
			@Override
			protected MiniGame getNewGame(SlashCommandInteractionEvent event)
			{
				return new LightOutGame();
			}
		});

		subcommands.put(FLIP, new FlipSubcommand(games));

		subcommands.put(BOARD, event ->
		{
			long userID = event.getUser().getIdLong();
			MiniGame playing = games.get(userID);

			if (playing == null) //沒有在玩遊戲 但還是使用了/light_out board
			{
				event.reply(JsonHandle.getString(userID, "mini_game.not_playing", "</light_out start:1211761952276217856>"))
						.setEphemeral(true).queue();
				return;
			}

			//已經有在玩遊戲
			event.reply(playing instanceof LightOutGame lightOut ? //是在玩關燈遊戲
							lightOut.getCurrent() :
							JsonHandle.getString(userID, "mini_game.playing_another_game", JsonHandle.getString(userID, playing + ".name")))
					.setEphemeral(true).queue();
		});

		subcommands.put(GIVE_UP, new PlayGameSubcommand(games)
		{
			@Override
			public void commandProcess(SlashCommandInteractionEvent event)
			{
				long userID = event.getUser().getIdLong();
				MiniGame playing = games.get(userID);

				if (playing instanceof LightOutGame) //是在玩關燈遊戲
					gameOver(event, JsonHandle.getString(userID, "light_out.gave_up")); //遊戲結束
				else if (playing != null) //是在玩遊戲 但不是關燈遊戲
					event.reply(JsonHandle.getString(userID, "mini_game.playing_another_game", JsonHandle.getString(userID, playing + ".name")))
							.setEphemeral(true).queue();
				else //沒有在玩遊戲 但還是使用了/light_out give_up
					event.reply(JsonHandle.getString(userID, "mini_game.no_game_gave_up")).setEphemeral(true).queue();
			}
		});
	}

	private static class FlipSubcommand extends PlayGameSubcommand
	{
		private FlipSubcommand(MiniGame.MiniGameMap games)
		{
			super(games);
		}

		@Override
		public void commandProcess(SlashCommandInteractionEvent event)
		{
			long userID = event.getUser().getIdLong();
			MiniGame playing = games.get(userID);

			if (playing == null) //沒有在玩任何遊戲
			{
				event.reply(JsonHandle.getString(userID, "mini_game.not_playing", "</light_out start:1211761952276217856>"))
						.setEphemeral(true)
						.queue();
				return;
			}
			if (!(playing instanceof LightOutGame lightOut)) //不是在玩關燈遊戲
			{
				event.reply(JsonHandle.getString(userID, "mini_game.playing_another_game", JsonHandle.getString(userID, playing + ".name")))
						.setEphemeral(true)
						.queue();
				return;
			}

			int row = event.getOption("row", 1, OptionMapping::getAsInt) - 1; //列
			int column = event.getOption("column", 1, OptionMapping::getAsInt) - 1; //行

			if (!LightOutGame.isInBounds(row, column)) //範圍錯誤
			{
				event.reply("The arguments are not in bounds!").setEphemeral(true).queue();
				return;
			}

			if (!lightOut.flip(row, column)) //翻面之後遊戲繼續進行中
			{
				event.reply(lightOut.getCurrent()).setEphemeral(true).queue();
				return;
			}

			//翻面之後贏了
			long second = lightOut.getTimePassed();
			gameOver(event, JsonHandle.getString(userID, "light_out.game_over")
					+ JsonHandle.getString(userID, "mini_game.used_time", second / 60, second % 60)+ '\n' + lightOut.getCurrent());
		}
	}
}