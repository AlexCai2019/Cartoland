package cartoland.methods;

import java.util.Map;

public interface IMaybeMap
{
	default String maybeMapGet(Object maybeMap, String key, String fallback)
	{
		return maybeMap instanceof Map<?,?> map && map.get(key) instanceof CharSequence cs ? cs.toString() : fallback;
	}

	default String maybeMapGet(Object maybeMap, String key)
	{
		return maybeMapGet(maybeMap, key, ""); //fallback是空字串
	}

	@SuppressWarnings("unchecked")
	default<T> T maybeMapGet(Object maybeMap, String key, T fallback, Class<T> type)
	{
		if (type == String.class)
			return (T) maybeMapGet(maybeMap, key, (String) fallback);

		if (maybeMap instanceof Map<?, ?> map)
		{
			Object o = map.get(key);
			return type.isInstance(o) ? (T) o : fallback; //疑似是map 試圖取得value 否則就回傳fallback
		}

		return fallback;
	}
}