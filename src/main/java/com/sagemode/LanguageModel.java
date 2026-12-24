package com.sagemode;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Word meanings for the offline Sage: a vector (list of numbers) per common English word, where words
 * with similar meanings have similar vectors, plus WordNet synonyms. Built by tools/language-builder.
 */
class LanguageModel
{
	private final Map<String, byte[]> vectors;
	private final Map<String, Integer> ranks = new HashMap<>(); // 0 = the most common word
	private final int dims;
	private final Map<String, List<String>> synonyms;

	LanguageModel(Map<String, byte[]> vectors, int dims, Map<String, List<String>> synonyms)
	{
		this.vectors = vectors;
		this.dims = dims;
		this.synonyms = synonyms == null ? Collections.emptyMap() : synonyms;
	}

	/** Reads language.bin.gz (already un-gzipped): "SGLV", count, dims, then word + one byte per dimension. */
	static LanguageModel read(InputStream in, Map<String, List<String>> synonyms) throws IOException
	{
		DataInputStream data = new DataInputStream(in);
		byte[] magic = new byte[4];
		data.readFully(magic);
		if (!"SGLV".equals(new String(magic, StandardCharsets.US_ASCII)))
		{
			throw new IOException("Not a Sage Mode language file");
		}
		int count = data.readInt();
		int dims = data.readInt();
		Map<String, byte[]> vectors = new HashMap<>(count * 2);
		Map<String, Integer> ranks = new HashMap<>(count * 2);
		for (int i = 0; i < count; i++)
		{
			byte[] word = new byte[data.readUnsignedByte()];
			data.readFully(word);
			byte[] vector = new byte[dims];
			data.readFully(vector);
			String w = new String(word, StandardCharsets.UTF_8);
			vectors.put(w, vector);
			ranks.put(w, i);
		}
		LanguageModel model = new LanguageModel(vectors, dims, synonyms);
		model.ranks.putAll(ranks);
		return model;
	}

	/** How common a word is: 0 is the most common, large numbers are rare or unknown. */
	int rank(String word)
	{
		return ranks.getOrDefault(word, Integer.MAX_VALUE);
	}

	int size()
	{
		return vectors.size();
	}

	boolean knows(String word)
	{
		return vectors.containsKey(word);
	}

	List<String> synonymsOf(String word)
	{
		return synonyms.getOrDefault(word, Collections.emptyList());
	}

	/** How alike two words are in meaning, from about -1 to 1 (null if either is unknown). */
	Double similarity(String a, String b)
	{
		byte[] va = vectors.get(a);
		byte[] vb = vectors.get(b);
		if (va == null || vb == null)
		{
			return null;
		}
		long dot = 0;
		for (int i = 0; i < dims; i++)
		{
			dot += va[i] * vb[i];
		}
		return dot / (127.0 * 127.0);
	}

	/** The meaning of a group of words: the average of their vectors, scaled to length 1. Null if none are known. */
	double[] meaning(Collection<String> words)
	{
		double[] sum = new double[dims];
		int known = 0;
		for (String w : words)
		{
			byte[] v = vectors.get(w);
			if (v == null)
			{
				continue;
			}
			for (int i = 0; i < dims; i++)
			{
				sum[i] += v[i];
			}
			known++;
		}
		if (known == 0)
		{
			return null;
		}
		double norm = 0;
		for (double x : sum)
		{
			norm += x * x;
		}
		norm = Math.sqrt(norm);
		for (int i = 0; i < dims; i++)
		{
			sum[i] /= norm;
		}
		return sum;
	}

	static double cosine(double[] a, double[] b)
	{
		double dot = 0;
		for (int i = 0; i < a.length; i++)
		{
			dot += a[i] * b[i];
		}
		return dot;
	}
}
