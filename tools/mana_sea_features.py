"""魔潮海的装饰特征：只用原版特征类型和原版方块，写 configured_feature / placed_feature，返回三个群系的特征表。

职责：海草海带、磷光珊瑚带上的珊瑚与海泡菜、紫水晶簇（礁岛底倒挂、岛顶、紫水晶海床、崖壁侧生）、
崖壁色脉（海晶石 / 暗海晶石 / 紫水晶块，替换石头）、深海幽光（海晶灯柱、萤石、发光地衣）。
"""
from mana_sea_common import DATA, NS, SHALLOWS, REACH, ABYSS, write, state

CF, PF = DATA / 'configured_feature', DATA / 'placed_feature'
CORAL_BLOCKS = ['minecraft:tube_coral_block', 'minecraft:brain_coral_block', 'minecraft:bubble_coral_block',
                'minecraft:fire_coral_block', 'minecraft:horn_coral_block']
WALL_BLOCKS = ['minecraft:amethyst_block', 'minecraft:dark_prismarine', 'minecraft:prismarine']
OPPOSITE = {'north': [0, 0, 1], 'south': [0, 0, -1], 'east': [-1, 0, 0], 'west': [1, 0, 0]}

# 第 6 阶段（地下矿石，这里只放崖壁色脉）与第 9 阶段（植被装饰）各一份总顺序；每个群系取子序列，不会排出顺序环。
VEINS = ['mana_sea_vein_prismarine', 'mana_sea_vein_dark_prismarine', 'mana_sea_vein_amethyst']
VEGETATION = ['mana_sea_seagrass', 'mana_sea_kelp', 'mana_sea_kelp_forest', 'mana_sea_ribbon_crown',
              'mana_sea_ribbon_coral', 'mana_sea_ribbon_pickles', 'mana_sea_crystal_bed',
              'mana_sea_crystal_wall_north', 'mana_sea_crystal_wall_south', 'mana_sea_crystal_wall_east',
              'mana_sea_crystal_wall_west', 'mana_sea_crystal_hanging', 'mana_sea_crystal_reef_top',
              'mana_sea_glow_column', 'mana_sea_glowstone', 'mana_sea_glow_lichen']
WALLS = ['mana_sea_crystal_wall_north', 'mana_sea_crystal_wall_south', 'mana_sea_crystal_wall_east', 'mana_sea_crystal_wall_west']
PER_BIOME = {
    SHALLOWS: ([], ['mana_sea_seagrass', 'mana_sea_kelp', 'mana_sea_ribbon_crown', 'mana_sea_ribbon_coral',
                    'mana_sea_ribbon_pickles']),
    REACH: (['mana_sea_vein_prismarine', 'mana_sea_vein_dark_prismarine'],
            ['mana_sea_seagrass', 'mana_sea_kelp_forest', 'mana_sea_ribbon_crown', 'mana_sea_ribbon_coral',
             'mana_sea_ribbon_pickles', 'mana_sea_crystal_bed', *WALLS, 'mana_sea_crystal_hanging', 'mana_sea_crystal_reef_top']),
    ABYSS: (['mana_sea_vein_dark_prismarine', 'mana_sea_vein_amethyst'],
            ['mana_sea_seagrass', 'mana_sea_kelp_forest', 'mana_sea_crystal_bed', *WALLS,
             'mana_sea_glow_column', 'mana_sea_glowstone', 'mana_sea_glow_lichen']),
}


# ---------------------------------------------------------------- 写法

def floor_scan(*filters):
    """在海底：方块列里海底上面那一格（OCEAN_FLOOR 高度图），再加过滤和群系检查。"""
    return [{'type': 'minecraft:in_square'}, {'type': 'minecraft:heightmap', 'heightmap': 'OCEAN_FLOOR'}, *filters,
            {'type': 'minecraft:biome'}]


def pred(predicate):
    return {'type': 'minecraft:block_predicate_filter', 'predicate': predicate}


def water():
    return {'type': 'minecraft:matching_fluids', 'fluids': 'minecraft:water'}


def below_is(blocks, offset=(0, -1, 0)):
    return {'type': 'minecraft:matching_blocks', 'blocks': blocks, 'offset': list(offset)}


def all_of(*predicates):
    return {'type': 'minecraft:all_of', 'predicates': list(predicates)}


def survives(block_state):
    return {'type': 'minecraft:would_survive', 'state': block_state}


def noise_count(factor, ratio, offset=0.0):
    return {'type': 'minecraft:noise_based_count', 'noise_factor': factor, 'noise_offset': offset, 'noise_to_count_ratio': ratio}


def count(n):
    return {'type': 'minecraft:count', 'count': n}


def simple(name, provider):
    write(CF / f'{name}.json', {'type': 'minecraft:simple_block', 'config': {'to_place': provider}})


def weighted(*entries):
    return {'type': 'minecraft:weighted_state_provider', 'entries': [{'weight': w, 'data': s} for w, s in entries]}


def placed(name, feature, placement):
    write(PF / f'{name}.json', {'feature': feature, 'placement': placement})


def crystals(facing, waterlogged):
    w = 'true' if waterlogged else 'false'
    return weighted((3, state('minecraft:amethyst_cluster', facing=facing, waterlogged=w)),
                    (2, state('minecraft:large_amethyst_bud', facing=facing, waterlogged=w)),
                    (2, state('minecraft:medium_amethyst_bud', facing=facing, waterlogged=w)))


# ---------------------------------------------------------------- 特征

def plants():
    # 海草：浅海成片的草甸；海带：浅海稀疏，靛潮海与幽海成片的海带林（深处水深，海带能长到原版上限）。
    placed('mana_sea_seagrass', 'minecraft:seagrass_tall', [noise_count(64, 70, 0.2), *floor_scan()])
    placed('mana_sea_kelp', 'minecraft:kelp', [noise_count(80, 40), *floor_scan()])
    placed('mana_sea_kelp_forest', 'minecraft:kelp', [noise_count(60, 140, 0.3), *floor_scan()])


def ribbons():
    """磷光带：地表规则已经把珊瑚块铺成一条条窄带；这里只在珊瑚块上面放东西，所以装饰也连成带子。"""
    corals = [state(f'minecraft:{c}', waterlogged='true') for c in
              ['tube_coral', 'brain_coral', 'bubble_coral', 'fire_coral', 'horn_coral',
               'tube_coral_fan', 'brain_coral_fan', 'bubble_coral_fan', 'fire_coral_fan', 'horn_coral_fan']]
    simple('mana_sea_ribbon_coral', weighted(*[(1, s) for s in corals]))
    simple('mana_sea_ribbon_pickles', weighted(*[(5 - n, state('minecraft:sea_pickle', pickles=str(n), waterlogged='true'))
                                                 for n in range(1, 5)]))
    on_ribbon = pred(all_of(water(), below_is(CORAL_BLOCKS)))
    # 珊瑚和珊瑚扇铺满带面（每区块 96 次，只有落在珊瑚块上的算数）；海泡菜在带上发光；原版暖海珊瑚礁偶尔隆起成「礁冠」。
    placed('mana_sea_ribbon_coral', NS + 'mana_sea_ribbon_coral', [count(96), *floor_scan(on_ribbon)])
    placed('mana_sea_ribbon_pickles', NS + 'mana_sea_ribbon_pickles', [count(40), *floor_scan(on_ribbon)])
    placed('mana_sea_ribbon_crown', 'minecraft:warm_ocean_vegetation', [count(3), *floor_scan(on_ribbon)])


def crystal_features():
    """紫水晶簇只长在醒目的朝向上：礁岛底面倒挂（从海面和天上都看得到）、岛顶朝上、
    紫水晶海床上成簇朝上（像剖开的晶洞）、蓝紫崖壁上侧生。都不长在普通沙泥上。"""
    simple('mana_sea_crystal_hanging', crystals('down', False))
    simple('mana_sea_crystal_reef_top', crystals('up', False))
    simple('mana_sea_crystal_bed', crystals('up', True))
    for facing in OPPOSITE:
        simple(f'mana_sea_crystal_wall_{facing}', crystals(facing, True))
    # 倒挂：从海面上方往上找礁岛底面（地表规则铺的方解石），在它下面一格挂晶簇。每区块 48 次，没有岛的地方找不到就作罢。
    # 目标必须是方解石：泡泡的支撑面按整格算，只认实心面的话会找到 Y 96 起的天湖湖底，把晶簇挂到湖下面。
    placed('mana_sea_crystal_hanging', NS + 'mana_sea_crystal_hanging', [
        count(48), {'type': 'minecraft:in_square'},
        {'type': 'minecraft:height_range', 'height': {'type': 'minecraft:uniform', 'min_inclusive': {'absolute': 64},
                                                       'max_inclusive': {'absolute': 80}}},
        {'type': 'minecraft:environment_scan', 'direction_of_search': 'up', 'max_steps': 24,
         'allowed_search_condition': {'type': 'minecraft:matching_blocks', 'blocks': 'minecraft:air'},
         'target_condition': all_of({'type': 'minecraft:matching_blocks', 'blocks': 'minecraft:calcite'},
                                    {'type': 'minecraft:has_sturdy_face', 'direction': 'down'})},
        {'type': 'minecraft:random_offset', 'xz_spread': 0, 'y_spread': -1},
        pred(survives(state('minecraft:amethyst_cluster', facing='down', waterlogged='false'))),
        {'type': 'minecraft:biome'}])
    # 岛顶：MOTION_BLOCKING 在海面停在水面，水面上的空气格下面是水，晶簇活不了，只会落在岛上；每区块 10 次，比倒挂少。
    # 脚下限定为岛顶的海晶石 / 暗海晶石：天湖侧壁顶上那圈泡泡也有实心顶面，不限定会长在湖沿上。
    placed('mana_sea_crystal_reef_top', NS + 'mana_sea_crystal_reef_top', [
        count(10), {'type': 'minecraft:in_square'}, {'type': 'minecraft:heightmap', 'heightmap': 'MOTION_BLOCKING'},
        pred(all_of({'type': 'minecraft:matching_blocks', 'blocks': 'minecraft:air'},
                    below_is(['minecraft:prismarine', 'minecraft:dark_prismarine']),
                    survives(state('minecraft:amethyst_cluster', facing='up', waterlogged='false')))),
        {'type': 'minecraft:biome'}])
    # 紫水晶海床：只长在紫水晶块和暗海晶石上，每区块 40 次。
    placed('mana_sea_crystal_bed', NS + 'mana_sea_crystal_bed', [
        count(40), *floor_scan(pred(all_of(water(), below_is(['minecraft:amethyst_block', 'minecraft:dark_prismarine']))))])
    # 崖壁侧生：在 Y 16–56 的水里随机取点，背后是蓝紫色脉（色脉特征换出来的方块）才长，朝外；每个朝向每区块 64 次。
    for facing, back in OPPOSITE.items():
        placed(f'mana_sea_crystal_wall_{facing}', NS + f'mana_sea_crystal_wall_{facing}', [
            count(64), {'type': 'minecraft:in_square'},
            {'type': 'minecraft:height_range', 'height': {'type': 'minecraft:uniform', 'min_inclusive': {'absolute': 16},
                                                           'max_inclusive': {'absolute': 56}}},
            pred(all_of(water(), below_is(WALL_BLOCKS, back),
                        survives(state('minecraft:amethyst_cluster', facing=facing, waterlogged='true')))),
            {'type': 'minecraft:biome'}])


def veins():
    """崖壁色脉：把石头换成海晶石、暗海晶石、紫水晶块的团块。只换石头，海床表面由地表规则管，
    露出来的是陡坎、沟槽侧壁和涡流凹地的内壁，让深处的崖面也是蓝紫色。不是矿物，不掉矿。"""
    for name, block, size, n, lo, hi in [
        ('mana_sea_vein_prismarine', 'minecraft:prismarine', 28, 10, 28, 58),
        ('mana_sea_vein_dark_prismarine', 'minecraft:dark_prismarine', 28, 10, 10, 46),
        ('mana_sea_vein_amethyst', 'minecraft:amethyst_block', 16, 6, 8, 34),
    ]:
        write(CF / f'{name}.json', {'type': 'minecraft:ore', 'config': {
            'discard_chance_on_air_exposure': 0.0, 'size': size,
            'targets': [{'state': state(block), 'target': {'predicate_type': 'minecraft:tag_match',
                                                           'tag': 'minecraft:base_stone_overworld'}}]}})
        placed(name, NS + name, [count(n), {'type': 'minecraft:in_square'},
                                 {'type': 'minecraft:height_range', 'height': {'type': 'minecraft:uniform',
                                  'min_inclusive': {'absolute': lo}, 'max_inclusive': {'absolute': hi}}},
                                 {'type': 'minecraft:biome'}])


def glow():
    """深海幽光：不铺成片的光，只放零星亮点。"""
    # 海晶灯柱：1–3 格海晶石砖托一盏海晶灯，像沉在海底的灯标；约每 3 个区块一根。
    write(CF / 'mana_sea_glow_column.json', {'type': 'minecraft:block_column', 'config': {
        'direction': 'up', 'allowed_placement': water(), 'prioritize_tip': True,
        'layers': [{'height': {'type': 'minecraft:uniform', 'min_inclusive': 1, 'max_inclusive': 3},
                    'provider': {'type': 'minecraft:simple_state_provider', 'state': state('minecraft:prismarine_bricks')}},
                   {'height': 1, 'provider': {'type': 'minecraft:simple_state_provider', 'state': state('minecraft:sea_lantern')}}]}})
    placed('mana_sea_glow_column', NS + 'mana_sea_glow_column', [{'type': 'minecraft:rarity_filter', 'chance': 3},
                                                                 *floor_scan(pred(water()))])
    # 萤石：嵌在沙砾和黏土上，约每 3 个区块一块。
    simple('mana_sea_glowstone', {'type': 'minecraft:simple_state_provider', 'state': state('minecraft:glowstone')})
    placed('mana_sea_glowstone', NS + 'mana_sea_glowstone', [{'type': 'minecraft:rarity_filter', 'chance': 3},
                                                             *floor_scan(pred(water()))])
    # 发光地衣：贴暗海晶石、紫水晶块和崖壁生长，每区块 14 簇。
    write(CF / 'mana_sea_glow_lichen.json', {'type': 'minecraft:multiface_growth', 'config': {
        'block': 'minecraft:glow_lichen',
        'can_be_placed_on': ['minecraft:dark_prismarine', 'minecraft:prismarine', 'minecraft:amethyst_block',
                             'minecraft:gravel', 'minecraft:clay', 'minecraft:stone'],
        'can_place_on_ceiling': False, 'can_place_on_floor': True, 'can_place_on_wall': True,
        'chance_of_spreading': 0.6, 'search_range': 8}})
    placed('mana_sea_glow_lichen', NS + 'mana_sea_glow_lichen', [count(14), *floor_scan(pred(water()))])


def write_all():
    """写全部特征，返回 {群系: 11 个阶段的特征表}。"""
    plants()
    ribbons()
    crystal_features()
    veins()
    glow()
    steps = {}
    for name, (ores, vegetation) in PER_BIOME.items():
        assert [v for v in VEINS if v in ores] == ores, name
        assert [v for v in VEGETATION if v in vegetation] == vegetation, name
        s = [[] for _ in range(11)]
        s[6] = [NS + v for v in ores]
        s[9] = [NS + v for v in vegetation]
        steps[name] = s
    return steps
