package com.sagemode;

import com.google.gson.Gson;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.concurrent.ScheduledExecutorService;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.Filepath;

/**
 * A list of questions and answers on this computer, so wrong answers can be fixed later. One JSON object per
 * line in .runelite/plugin-data/sage-mode/questions.jsonl. Nothing is ever sent anywhere.
 */
@Slf4j
class SageLog
{
	static final String FILE = "questions.jsonl";
	private static final long FULL = 1_000_000; // bytes; then it's set aside and a new one started

	enum Verdict
	{
		/** The player clicked "Thanks!". */
		GOOD,
		/** The player clicked "That's not what I meant." */
		WRONG,
		/** The Sage knew he had no answer. */
		STUMPED
	}

	private static class Line
	{
		String date;
		Verdict verdict;
		String question;
		String answer;
		String meant;    // how the player put it the second time, if they did
		String previous; // the question before, since "where is it?" means nothing alone
	}

	private final Gson gson;
	private final ScheduledExecutorService executor;
	private final Callable<Filepath> folder;

	SageLog(Gson gson, ScheduledExecutorService executor, Callable<Filepath> folder)
	{
		this.gson = gson;
		this.executor = executor;
		this.folder = folder;
	}

	/** Adds a line, off the client thread. {@code player} is taken out of the text. */
	void add(Verdict verdict, String question, String answer, String meant, String previous, String player)
	{
		Line line = new Line();
		line.date = LocalDate.now().toString();
		line.verdict = verdict;
		line.question = anonymous(question, player);
		line.answer = anonymous(answer, player);
		line.meant = anonymous(meant, player);
		line.previous = anonymous(previous, player);
		executor.submit(() -> write(gson.toJson(line) + "\n"));
	}

	static String anonymous(String text, String player)
	{
		return text == null || player == null || player.trim().isEmpty() ? text : text.replace(player, "[player]");
	}

	private synchronized void write(String line)
	{
		try
		{
			Filepath dir = folder.call();
			dir.createDirectories();
			Filepath file = dir.joinSegment(FILE);
			if (file.exists() && file.size() > FULL)
			{
				file.moveTo(dir.joinSegment("questions-old.jsonl"), StandardCopyOption.REPLACE_EXISTING);
			}
			file.write(line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		}
		catch (Exception ex)
		{
			log.warn("Sage Mode couldn't write to its question log", ex);
		}
	}
}
