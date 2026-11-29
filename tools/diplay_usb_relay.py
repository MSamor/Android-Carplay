#!/usr/bin/env python3
"""Relay the mCarPlay debug endpoint over ADB to a local DiPlay emulator."""

import argparse
import asyncio
import re
import socket
import struct
import time

async def pipe(source, dest):
    while chunk := await source.read(65536):
        dest.write(chunk)
        await dest.drain()
    if dest.can_write_eof():
        dest.write_eof()

async def handle(args, reader, writer):
    relay = None
    replied = False
    try:
        ver, count = await reader.readexactly(2)
        methods = await reader.readexactly(count)
        if ver != 5 or 0 not in methods:
            writer.write(b'\x05\xff')
            await writer.drain()
            return
        writer.write(b'\x05\x00')
        await writer.drain()
        ver, command, reserved, address_type = await reader.readexactly(4)
        if (ver, command, reserved, address_type) != (5, 1, 0, 1):
            raise OSError('Expected SOCKS5 IPv4 CONNECT')
        address = socket.inet_ntoa(await reader.readexactly(4))
        port = int.from_bytes(await reader.readexactly(2), 'big')
        if address != '127.0.0.2' or not port:
            raise OSError('Target outside the USB bench')
        relay = await asyncio.create_subprocess_exec(
            args.adb, '-s', args.emulator, 'shell', '-T', 'nc', args.receiver, str(port),
            stdin=asyncio.subprocess.PIPE, stdout=asyncio.subprocess.PIPE,
        )
        print(f'AVD TCP {port}', flush=True)
        writer.write(b'\x05\x00\x00\x01\x7f\x00\x00\x01\x00\x00')
        await writer.drain()
        replied = True
        tasks = [asyncio.create_task(pipe(reader, relay.stdin)), asyncio.create_task(pipe(relay.stdout, writer))]
        try:
            done, _ = await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
            for task in done:
                task.result()
        finally:
            for task in tasks:
                task.cancel()
            await asyncio.gather(*tasks, return_exceptions=True)
    except (OSError, asyncio.IncompleteReadError) as exc:
        print(f'USB relay: {exc}', flush=True)
        if not replied:
            writer.write(b'\x05\x05\x00\x01\x00\x00\x00\x00\x00\x00')
    finally:
        writer.close()
        if relay and relay.returncode is None:
            try:
                relay.terminate()
            except ProcessLookupError:
                pass
            await relay.wait()

async def capture(args, *command):
    process = await asyncio.create_subprocess_exec(
        args.adb, '-s', args.phone, *command,
        stdout=asyncio.subprocess.PIPE, stderr=asyncio.subprocess.PIPE,
    )
    try:
        output, _ = await asyncio.wait_for(process.communicate(), timeout=3)
        return output if process.returncode == 0 else b''
    except (asyncio.TimeoutError, asyncio.CancelledError):
        if process.returncode is None:
            process.kill()
        await process.wait()
        return b''


# These headers belong to SurfaceFlinger's per-display composition dump. Its
# display-id summary lists two identically named CarWith outputs in foreground.
DISPLAY_HEADER = re.compile(rb'^Display (\d+) \((physical|virtual), "([^"\n]*)"\)$', re.MULTILINE)
MAP_HANDOFF_GRACE_SECONDS = 2.5
MAP_OUTPUT_LAYER = re.compile(
    rb'^ +-[ ]Output Layer [^\n]*SurfaceView\[com\.autonavi\.minimap/'
    rb'com\.autonavi\.map\.activity\.UcarMapActivity\]',
    re.MULTILINE,
)


def find_map_display(displays):
    """Match the actual map surface to its capturable SurfaceFlinger output."""
    headers = list(DISPLAY_HEADER.finditer(displays))
    foreground_map = None
    for index, header in enumerate(headers):
        display_id, kind, name = header.groups()
        if kind != b'virtual' or name not in (b'com.xiaomi.ucar.minimap', b'com.miui.carlink'):
            continue
        end = headers[index + 1].start() if index + 1 < len(headers) else len(displays)
        if not MAP_OUTPUT_LAYER.search(displays, header.end(), end):
            continue
        if name == b'com.xiaomi.ucar.minimap':
            return display_id.decode()
        foreground_map = display_id.decode()
    return foreground_map


async def send_minimap(args, writer):
    try:
        display_id = None
        refresh_at = 0
        last_frame_at = None
        while True:
            if time.monotonic() >= refresh_at:
                displays = await capture(args, 'shell', 'dumpsys', 'SurfaceFlinger')
                display_id = find_map_display(displays)
                refresh_at = time.monotonic() + 1 if display_id else 0
            png = await capture(args, 'exec-out', 'screencap', '-p', '-d', display_id) if display_id else b''
            now = time.monotonic()
            if png.startswith(b'\x89PNG\r\n\x1a\n') and len(png) <= 4_000_000:
                last_frame_at = now
            else:
                refresh_at = 0
                if last_frame_at is not None and now - last_frame_at < MAP_HANDOFF_GRACE_SECONDS:
                    # Keep the displayed frame while CarWith moves the map surface.
                    await asyncio.sleep(0.05)
                    continue
                png = b''
            writer.write(struct.pack('>I', len(png)) + png)
            await asyncio.wait_for(writer.drain(), timeout=3)
            await asyncio.sleep(0.2 if png else 0.5)
    except (OSError, asyncio.TimeoutError):
        pass
    finally:
        writer.close()


async def main(args):
    server = await asyncio.start_server(
        lambda reader, writer: handle(args, reader, writer), '127.0.0.1', 18880,
    )
    async with server:
        print('USB relay ready on 127.0.0.1:18880', flush=True)
        if args.phone:
            minimap = await asyncio.start_server(
                lambda _, writer: send_minimap(args, writer), '127.0.0.1', 18881,
            )
            async with minimap:
                print('CarWith minimap capture ready on 127.0.0.1:18881', flush=True)
                await server.serve_forever()
        else:
            await server.serve_forever()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('emulator')
    parser.add_argument('--adb', default='adb')
    parser.add_argument('--phone', help='ADB serial of the Xiaomi phone for independent map capture')
    parser.add_argument('--receiver', default='127.0.0.1', choices=('127.0.0.1', '10.0.2.17'))
    arguments = parser.parse_args()
    if not arguments.emulator.startswith('emulator-') or not arguments.emulator[9:].isdigit():
        parser.error('Expected a local emulator serial, such as emulator-5684')
    try:
        asyncio.run(main(arguments))
    except KeyboardInterrupt:
        pass
