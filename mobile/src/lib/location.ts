import * as Location from 'expo-location';

import type { components } from '@/api/schema';
import { request } from '@/lib/api';
import type { Connection } from '@/lib/server';

/** source: CITY, DEVICE, or DEFAULT (the server's configured Seoul, never saved). */
export type WeatherPlace = components['schemas']['PlaceView'];

/** Saves the one weather place; the server rounds again, so what comes back is what is kept. */
export function savePlace(connection: Connection, place: DevicePlace & { source: 'CITY' | 'DEVICE' }) {
  return request<WeatherPlace>(connection, '/closet/place', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(place),
  });
}

export type DevicePlace = { name: string; latitude: number; longitude: number };

/** 'DENIED' is an answer, not an error: the screen then asks for a city instead. */
export type DevicePlaceResult = { status: 'OK'; place: DevicePlace } | { status: 'DENIED' };

/** One decimal is about 10 km: nothing finer ever leaves the phone (work unit CL-10). */
export const roundCoord = (degrees: number) => Math.round(degrees * 10) / 10 + 0;

export const FALLBACK_NAME = '현재 위치';

/**
 * The phone's coarse place, foreground only, read once. Throws only when the position cannot be read (location off,
 * no fix); a refused permission comes back as DENIED. With ask false it never shows the permission prompt (the
 * quiet re-read when the app opens).
 */
export async function readDevicePlace({ ask = true }: { ask?: boolean } = {}): Promise<DevicePlaceResult> {
  const permission = ask ? await Location.requestForegroundPermissionsAsync() : await Location.getForegroundPermissionsAsync();
  if (!permission.granted) return { status: 'DENIED' };
  // the weather needs a town, not a street: the lowest accuracy is quicker and kinder to the battery
  const position = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Lowest });
  const latitude = roundCoord(position.coords.latitude);
  const longitude = roundCoord(position.coords.longitude);
  return { status: 'OK', place: { name: await placeName(latitude, longitude), latitude, longitude } };
}

/** The city (or its district) for the rounded point; the name is nice to have, so any failure is just "현재 위치". */
async function placeName(latitude: number, longitude: number): Promise<string> {
  try {
    const [address] = await Location.reverseGeocodeAsync({ latitude, longitude });
    const name = (address?.city || address?.district || address?.subregion || '').trim();
    return name ? name.slice(0, 80) : FALLBACK_NAME;
  } catch {
    return FALLBACK_NAME;
  }
}
