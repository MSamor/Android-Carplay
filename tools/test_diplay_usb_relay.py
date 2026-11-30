import struct
import unittest
from types import SimpleNamespace
from unittest.mock import AsyncMock, Mock, call, patch

from diplay_usb_relay import PNG_SIGNATURE, find_map_source, send_minimap


MAP_SURFACE = (
    b'  - Output Layer 0xab(83e6cb7 SurfaceView[com.autonavi.minimap/'
    b'com.autonavi.map.activity.UcarMapActivity](BLAST)#115435)\n'
)


class FindMapDisplayTest(unittest.TestCase):
    def test_uses_map_only_output_when_foreground_displays_share_a_name(self):
        displays = (
            b'Display 11 (virtual, "com.miui.carlink")\n'
            b'  - Output Layer 0xaa(com.miui.carlink/com.carwith.launcher.home.HomeActivity#115204)\n'
            b'Display 12 (virtual, "com.miui.carlink")\n' + MAP_SURFACE
        )
        self.assertEqual(find_map_source(displays), '12')

    def test_prefers_minimap_during_handoff(self):
        displays = (
            b'Display 12 (virtual, "com.miui.carlink")\n' + MAP_SURFACE
            + b'Display 13 (virtual, "com.xiaomi.ucar.minimap")\n' + MAP_SURFACE
        )
        self.assertEqual(find_map_source(displays), '13')

    def test_rejects_outputs_without_a_visible_map_surface(self):
        displays = (
            b'Display 11 (virtual, "com.miui.carlink")\n'
            b'Display 13 (virtual, "com.xiaomi.ucar.minimap")\n'
            b'Display 14 (virtual, "unrelated")\n' + MAP_SURFACE
        )
        self.assertIsNone(find_map_source(displays))

    def test_does_not_attribute_phone_display_layers_to_the_previous_virtual_display(self):
        displays = (
            b'Display 11 (virtual, "com.miui.carlink")\n'
            b'Display 22 (physical, "")\n' + MAP_SURFACE
        )
        self.assertIsNone(find_map_source(displays))


class MinimapCaptureTest(unittest.IsolatedAsyncioTestCase):
    async def test_forwards_native_frame_without_changing_display_configuration(self):
        args = SimpleNamespace()
        displays = b'Display 13 (virtual, "com.xiaomi.ucar.minimap")\n' + MAP_SURFACE
        png = PNG_SIGNATURE + b'\0\0\0\rIHDR' + struct.pack('>II', 1134, 892)
        writer = Mock(drain=AsyncMock(side_effect=OSError))
        with patch('diplay_usb_relay.capture', new=AsyncMock(side_effect=[displays, png])) as adb:
            await send_minimap(args, writer)

        self.assertEqual(adb.await_args_list, [
            call(args, 'shell', 'dumpsys', 'SurfaceFlinger'),
            call(args, 'exec-out', 'screencap', '-p', '-d', '13'),
        ])
        writer.write.assert_called_once_with(struct.pack('>I', len(png)) + png)
        writer.close.assert_called_once_with()
