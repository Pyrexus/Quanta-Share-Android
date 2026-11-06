import { readFileSync } from 'node:fs';
import { spawnSync } from 'node:child_process';

const releasePackage = 'app.quantashare.android';
const debugPackage = `${releasePackage}.debug`;
const releaseSha1 = '982e3dcf12bd81ed83f382737bb1236dad3b5944';

function requireValue(condition, message) {
  if (!condition) throw new Error(message);
}

function readConfiguration(path) {
  let configuration;
  try { configuration = JSON.parse(readFileSync(path, 'utf8')); }
  catch { throw new Error('Firebase configuration is missing or is not valid JSON.'); }
  requireValue(configuration.project_info?.project_id === 'quanta-share-100coldice', 'Unexpected Firebase project.');
  requireValue(Array.isArray(configuration.client), 'Firebase Android clients are missing.');
  const clients = new Map();
  for (const packageName of [releasePackage, debugPackage]) {
    const client = configuration.client.find(item => item.client_info?.android_client_info?.package_name === packageName);
    requireValue(client, `Firebase configuration is missing ${packageName}.`);
    requireValue(client.client_info.mobilesdk_app_id?.startsWith(`1:${configuration.project_info.project_number}:android:`), `Firebase app ID is invalid for ${packageName}.`);
    const webClient = client.oauth_client?.find(item => item.client_type === 3 && item.client_id?.endsWith('.apps.googleusercontent.com'));
    requireValue(webClient, `Google Web OAuth client is missing for ${packageName}. Download the configuration after enabling Google sign-in.`);
    const apiKey = client.api_key?.find(item => typeof item.current_key === 'string' && item.current_key.length > 0)?.current_key;
    requireValue(apiKey, `Firebase API key is missing for ${packageName}.`);
    clients.set(packageName, { client, webClientId: webClient.client_id, apiKey });
  }
  const release = clients.get(releasePackage);
  requireValue(release.webClientId === clients.get(debugPackage).webClientId, 'Debug and release must use the same Google Web OAuth client.');
  requireValue(release.client.oauth_client?.some(item => item.client_type === 1 &&
    item.android_info?.package_name === releasePackage &&
    item.android_info?.certificate_hash?.replaceAll(':', '').toLowerCase() === releaseSha1),
  'Firebase configuration does not include the existing release signing certificate.');
  return { configuration, release };
}

function runAapt(aapt2, args) {
  const result = spawnSync(aapt2, args, { encoding: 'utf8', windowsHide: true, maxBuffer: 32 * 1024 * 1024 });
  requireValue(!result.error && result.status === 0, 'Could not inspect the release APK with aapt2.');
  return result.stdout;
}

function verifyApk(aapt2, apk, configuration, release) {
  const metadata = runAapt(aapt2, ['dump', 'badging', apk]);
  requireValue(metadata.includes(`package: name='${releasePackage}'`), 'The APK does not use the release application ID.');
  const resources = runAapt(aapt2, ['dump', 'resources', apk]);
  const expected = {
    default_web_client_id: release.webClientId,
    google_app_id: release.client.client_info.mobilesdk_app_id,
    google_api_key: release.apiKey,
    project_id: configuration.project_info.project_id,
  };
  for (const [name, value] of Object.entries(expected)) {
    const match = resources.match(new RegExp(`\\bstring/${name}\\s*\\r?\\n\\s*\\(\\)\\s*"([^"]*)"`));
    requireValue(match?.[1] === value, `Release APK is missing or has incorrect ${name}. Google sign-in configuration must survive resource shrinking.`);
  }
}

try {
  const [path, ...args] = process.argv.slice(2);
  requireValue(path, 'Usage: node scripts/verify-firebase.mjs <google-services.json> [--apk <release.apk> --aapt2 <aapt2>]');
  const options = new Map();
  for (let index = 0; index < args.length; index += 2) {
    requireValue(['--apk', '--aapt2'].includes(args[index]) && args[index + 1], 'Invalid APK verification arguments.');
    options.set(args[index], args[index + 1]);
  }
  requireValue(options.has('--apk') === options.has('--aapt2'), 'APK verification requires both --apk and --aapt2.');
  const { configuration, release } = readConfiguration(path);
  if (options.has('--apk')) {
    verifyApk(options.get('--aapt2'), options.get('--apk'), configuration, release);
    console.log('Verified production Firebase and Google OAuth settings in the optimized release APK.');
  } else {
    console.log('Verified production Firebase configuration for release and debug.');
  }
} catch (error) {
  console.error(error.message);
  process.exitCode = 1;
}
