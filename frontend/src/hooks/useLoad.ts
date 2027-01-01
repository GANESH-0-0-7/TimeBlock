import { useCallback, useEffect, useState, type DependencyList } from "react";
import { errorMessage } from "../api/client";

/** Loads data when deps change; late responses from earlier deps are ignored. */
export function useLoad<T>(loader: () => Promise<T>, deps: DependencyList) {
  const [state, setState] = useState<{ data?: T; error?: string; loading: boolean }>({ loading: true });
  const [version, setVersion] = useState(0);
  const key = JSON.stringify(deps);
  const [loadedKey, setLoadedKey] = useState(key);

  useEffect(() => {
    let live = true;
    setState((s) => ({ ...s, loading: true, error: undefined }));
    loader().then(
      (data) => { if (live) { setState({ data, loading: false }); setLoadedKey(key); } },
      (e) => { if (live) { setState({ error: errorMessage(e), loading: false }); setLoadedKey(key); } },
    );
    return () => { live = false; };
    // loader is intentionally keyed by deps
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, version]);

  const reload = useCallback(() => setVersion((v) => v + 1), []);
  const stale = loadedKey !== key;
  return { data: stale ? undefined : state.data, error: stale ? undefined : state.error, loading: stale || state.loading, reload };
}
