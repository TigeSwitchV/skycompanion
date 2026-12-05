package dev.tige.skycompanion.loader;

import java.util.ArrayList;
import java.util.List;

/** Short notices from the launch, shown as toasts on the title screen by {@link LoaderClient}. */
final class Messages {
	private Messages() {}

	record Notice(String title, String body) {}

	private static final List<Notice> pending = new ArrayList<>();

	static synchronized void add(String title, String body) {
		pending.add(new Notice(title, body));
	}

	static synchronized List<Notice> take() {
		List<Notice> out = new ArrayList<>(pending);
		pending.clear();
		return out;
	}
}
