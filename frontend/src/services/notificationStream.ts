import { useAuth } from "../store/auth";

/** Server-sent events over fetch, because EventSource cannot send an Authorization header. */
export function openNotificationStream(onNotification: () => void): () => void {
  const controller = new AbortController();
  const run = async () => {
    while (!controller.signal.aborted) {
      try {
        const token = useAuth.getState().token;
        const response = await fetch("/api/v1/notifications/stream", { headers: { Authorization: `Bearer ${token}` }, signal: controller.signal });
        const reader = response.ok ? response.body?.getReader() : undefined;
        const decoder = new TextDecoder();
        while (reader) {
          const { done, value } = await reader.read();
          if (done) break;
          if (decoder.decode(value).includes("event:notification")) onNotification();
        }
      } catch { /* reconnect below */ }
      await new Promise((resolve) => setTimeout(resolve, 10_000));
    }
  };
  void run();
  return () => controller.abort();
}
