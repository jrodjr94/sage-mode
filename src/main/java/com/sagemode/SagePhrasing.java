package com.sagemode;

import java.util.regex.Pattern;

/**
 * Sees through the way a request is wrapped. "Can you help me train strength", "i wanna train strength" and
 * "teach me how to train strength" all become "how do i train strength", so every other rule only has to
 * understand one version of each question.
 */
final class SagePhrasing
{
	private static final String VERB = "(?:train|level|raise|improve|boost|grind|gain|get|make|earn|kill|fight|beat|defeat|solo|slay|find|buy|sell|craft|smith|smithing|smelt|cook|"
		+ "brew|fletch|bake|mine|chop|cut|fish|catch|start|do|finish|complete|begin|unlock|use|wear|wield|equip|go|travel|teleport|heal|restore|recharge|"
		+ "trade|join|add|become|afford|farm|plant|grow|hunt|trap|pickpocket|steal|burn|bury|build|cast|alch|alchemy|progress|play|learn|move|change|hide|turn|save|reach|hit|tan|spin|enchant|upgrade|pick|choose|work)";

	/** {pattern, replacement}, applied in order until nothing changes. */
	private static final Object[][] RULES = {
		// opening words
		{p("^(?:hey|hi|hello|yo|ok|okay|so|well|alright|also|and|but|then|now|wait|oh|listen|look|question|quick question|sir|um|yes|no|lol) (?=\\S+ \\S+ \\S+)"), ""},
		{p("^(?:i was wondering|im wondering|i wonder|do you know|you know|any idea|any clue|i want to know|i need to know|id like to know|i would like to know|curious|im curious|remind me|let me know)(?: if you (?:know|can|could))?(?: about)? "), ""},
		{p("^(?:can|could|would|will|cant) you (?:please |possibly |maybe |also |just |quickly )*"), ""},
		{p("^(?:would you mind|is there any way you can|are you able to|i want you to|i need you to|you should) "), ""},
		{p("^(?:please|kindly) "), ""},
		{p(" (?:please|thanks|thank you|if you can|if possible|real quick|for a sec|asap|man|my friend|old man)$"), ""},
		// "tell me where..." is just "where..."
		{p("^(?:tell me|show me|explain to me|explain|give me an idea|lmk|find out|look up|check) (?:exactly )?(?=(?:what|whats|where|how|who|whos|which|when|why|if|the best|the fastest) )"), ""},
		{p("^(?:teach|show|tell) me (?:how )?(?:to |the way to )(?=" + VERB + "\\b)"), "how do i "},
		{p("^(?:teach|show|tell) me (?:about |some |a few )?(?=\\w+ (?:tips|tricks|advice|methods))"), ""},
		// "help me train strength"
		{p("^(?:i need |need |i want |i could use |looking for |give me |i require )(?:some |a little |a bit of |your )?(?:help|advice|tips|guidance|assistance)(?: with| on| for| to|ing)? "), "help me "},
		{p("^help(?: me)?(?: out)?(?: with| to)?(?: my)? (?=" + VERB + "\\b)"), "how do i "},
		{p("^help(?: me)?(?: out)? (?:with |on )?training "), "how do i train "},
		{p("^help(?: me)? (?:with|on) (?:levell?ing|training|raising|grinding) "), "how do i train "},
		// "i want to train strength"
		{p("^(?:i |im |i am |ive |we )?(?:really |still |just |kind of )?(?:want|need|have|got|would like|like|love|am looking|looking|trying|am trying|going|about|ready|plan|planning|hoping|wish) to (?:go )?(?=" + VERB + "\\b)"), "how do i "},
		{p("^id (?:like|love) to (?=" + VERB + "\\b)"), "how do i "},
		{p("^(?:how would|how should|how could|how might|how can|how does|how am|how did) (?:i|you|one|we|someone|a player|a noob|a beginner) (?:go about |start |be able to )?(?=" + VERB + "\\b)"), "how do i "},
		{p("^(?:how do|how can|how should) (?:you|we|one|people|players) "), "how do i "},
		{p("^how to "), "how do i "},
		{p("^how do i (?:go about |get started |start )?(?:to )?(?:training|levell?ing) "), "how do i train "},
		{p("^(?:is there|are there|whats|what is|what are|what would be|got|do you have|know|you know|suggest|recommend|any)(?: any| some| a| the| me)*(?= (?:best|better|fastest|quickest|good|easy|easier|cheap|decent|tips|advice|way|ways|spots?|places?|methods?)\\b)"), ""},
		{p("^ +"), ""},
		{p("\\bhow do i how do i\\b"), "how do i"},
		{p("^(?:is it possible to|am i able to|do i get to|may i) "), "can i "},
	};

	private SagePhrasing()
	{
	}

	private static Pattern p(String regex)
	{
		return Pattern.compile(regex);
	}

	static String simplify(String text)
	{
		String t = text;
		for (int round = 0; round < 4; round++)
		{
			String before = t;
			for (Object[] rule : RULES)
			{
				String next = ((Pattern) rule[0]).matcher(t).replaceFirst((String) rule[1]).trim();
				t = next.isEmpty() ? t : next;
			}
			if (t.equals(before))
			{
				break;
			}
		}
		return t;
	}
}
