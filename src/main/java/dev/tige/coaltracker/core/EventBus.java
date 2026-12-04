package dev.tige.coaltracker.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Minimal in-process event bus. Events are plain objects; listeners subscribe by exact class.
 * Everything is posted and handled on the client thread.
 */
public final class EventBus {
	private final Map<Class<?>, List<Consumer<Object>>> listeners = new ConcurrentHashMap<>();

	@SuppressWarnings("unchecked")
	public <T> void subscribe(Class<T> type, Consumer<? super T> listener) {
		listeners.computeIfAbsent(type, k -> new ArrayList<>()).add((Consumer<Object>) listener);
	}

	public void post(Object event) {
		List<Consumer<Object>> list = listeners.get(event.getClass());
		if (list == null) return;
		for (int i = 0; i < list.size(); i++) {
			try {
				list.get(i).accept(event);
			} catch (Throwable t) {
				Mod.LOG.warn("Listener failed for {}", event.getClass().getSimpleName(), t);
			}
		}
	}
}
