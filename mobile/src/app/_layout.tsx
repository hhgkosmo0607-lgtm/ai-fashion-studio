import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import * as SplashScreen from 'expo-splash-screen';
import { useEffect, useState } from 'react';

import AppTabs from '@/components/app-tabs';
import { ConnectScreen } from '@/components/connect-screen';
import { showRemindersInForeground } from '@/lib/notifications';
import { ServerProvider, useServer } from '@/lib/server';

SplashScreen.preventAutoHideAsync();
showRemindersInForeground();

export default function RootLayout() {
  const [client] = useState(() => new QueryClient({ defaultOptions: { queries: { retry: 1, staleTime: 15_000 } } }));
  return (
    <QueryClientProvider client={client}>
      <ServerProvider>
        <Gate />
      </ServerProvider>
    </QueryClientProvider>
  );
}

/** Nothing works without the server, so until one is connected the app shows only the connect screen. */
function Gate() {
  const { loading, connection } = useServer();
  useEffect(() => {
    if (!loading) SplashScreen.hideAsync();
  }, [loading]);
  if (loading) return null;
  return connection ? <AppTabs /> : <ConnectScreen />;
}
