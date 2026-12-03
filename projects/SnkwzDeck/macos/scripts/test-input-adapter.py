"""Exercise the actual dynamically loaded adapter with a deterministic libretro core."""
import ctypes as c, os, pathlib, subprocess, tempfile, sys
root = pathlib.Path(__file__).resolve().parents[1]
if len(sys.argv) == 3:
    adapter = c.CDLL(sys.argv[1])
    assert not adapter.retro_load_game(None)
    print('PASS: unavailable underlying core fails safely')
    sys.exit(0)
with tempfile.TemporaryDirectory(prefix='snkwz-input-test-') as temp:
    folder = pathlib.Path(temp)
    fake = folder / 'fake-input.dylib'
    bridge = folder / 'adapter.dylib'
    for source, output in [(root/'Tests/FakeInputCore.c', fake), (root/'Native/input_adapter.c', bridge)]:
        subprocess.run(['clang','-Wall','-Wextra','-Werror','-dynamiclib',str(source),'-o',str(output)],check=True)
    os.environ.update(SNKWZ_DECK_CORE=str(fake),SNKWZ_DECK_TURBO='257',SNKWZ_DECK_L2='257',SNKWZ_DECK_R2='514')
    adapter = c.CDLL(str(bridge))
    adapter.retro_get_memory_data.restype = c.c_void_p
    adapter.retro_serialize_size.restype = c.c_size_t
    adapter.retro_serialize.argtypes = [c.c_void_p,c.c_size_t]
    adapter.retro_serialize.restype = c.c_bool
    adapter.retro_unserialize.argtypes = [c.c_void_p,c.c_size_t]
    adapter.retro_unserialize.restype = c.c_bool
    raw = 0
    @c.CFUNCTYPE(c.c_bool,c.c_uint,c.c_void_p)
    def environment(command, data): return False
    @c.CFUNCTYPE(None)
    def poll(): pass
    @c.CFUNCTYPE(c.c_int16,c.c_uint,c.c_uint,c.c_uint,c.c_uint)
    def state(port, device, index, button):
        if port == 1: return 1
        if device == 5: return 12345
        return (raw >> button) & 1 if button < 16 else raw
    adapter.retro_set_environment(environment)
    adapter.retro_set_input_poll(poll)
    adapter.retro_set_input_state(state)
    adapter.retro_init()
    assert adapter.retro_load_game(None)
    def frame():
        adapter.retro_run()
        values = c.cast(adapter.retro_get_memory_data(0),c.POINTER(c.c_uint))
        assert values[0] == values[1], 'individual and bitmask input must agree'
        assert values[2] == 1 and values[3] == 12345, 'player 2 and analog must pass through'
        assert values[4] == 1, 'core path must be the real core'
        return values[0]
    raw = 257 # A+B independent autofire
    assert [frame() for _ in range(6)] == [257,257,257,0,0,0]
    raw = 0; assert frame() == 0
    raw = 257; assert frame() == 257, 'repress starts immediately'
    raw = (1<<12) | (1<<3) # L2 combo plus ordinary Start
    assert frame() == 265, 'L2 emits A+B and preserves Start'
    raw = 0; assert frame() == 0
    raw = 1<<13; assert [frame() for _ in range(8)] == [514]*8, 'R2 combo without autofire stays held'
    raw = 0; assert frame() == 0
    raw = (1<<12) | (1<<13)
    assert frame() == 771, 'two macros may be held together'
    raw = 0; assert frame() == 0
    raw = 257
    assert [frame() for _ in range(4)] == [257,257,257,0]
    adapter.retro_reset(); assert frame() == 257, 'reset rearms held inputs'
    size = adapter.retro_serialize_size()
    saved = c.create_string_buffer(size)
    assert adapter.retro_serialize(saved,size) and adapter.retro_unserialize(saved,size)
    assert frame() == 257, 'state restore rearms input policy and forwards serialization'
    adapter.retro_unload_game(); adapter.retro_deinit()
    child_env = dict(os.environ, SNKWZ_DECK_CORE=str(folder/'missing.dylib'))
    subprocess.run([sys.executable,__file__,str(bridge),'missing'],env=child_env,check=True)
    print('PASS: native autofire, combinations, release/reset, bitmask/individual ABI, passthrough and save-state forwarding')
