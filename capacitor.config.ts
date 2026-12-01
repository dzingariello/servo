import type { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'io.github.dzingariello.servo',
  appName: 'Servo',
  webDir: 'www',
  backgroundColor: '#0b1a14',
  plugins: {
    // Native HTTP lets the app read Wahapedia points pages directly.
    CapacitorHttp: { enabled: true },
    SystemBars: { insetsHandling: 'css', initialViewportFitValueHint: 'cover', style: 'DARK' },
    SplashScreen: { launchShowDuration: 3000, launchAutoHide: true, backgroundColor: '#123d2b', showSpinner: false }
  }
};

export default config;
