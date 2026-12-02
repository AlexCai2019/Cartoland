package cartoland.methods;

import java.util.Map;

public interface IMaybeMap
{
	default String maybeMapGet(Object maybeMap, String key, String fallback)
	{
		return maybeMap instanceof Map<?,?> map && map.get(key) instanceof CharSequence cs ? cs.toString() : fallback; //寬鬆一點 用CharSequence
	}

	default String maybeMapGet(Object maybeMap, String key)
	{
		return maybeMapGet(maybeMap, key, ""); //fallback設為空字串
	}

	@SuppressWarnings("unchecked")
	default<T> T maybeMapGet(Object maybeMap, String key, T fallback, Class<T> type)
	{
		if (type == String.class) //類別是字串
			return (T) maybeMapGet(maybeMap, key, (String) fallback); //字串有字串的方法

		if (maybeMap instanceof Map<?, ?> map) //如果傳入的物件是Map
		{
			Object o = map.get(key); //嘗試get
			return type.isInstance(o) ? (T) o : fallback; //疑似是map 試圖取得value 否則就回傳fallback
		}

		return fallback;
	}
}