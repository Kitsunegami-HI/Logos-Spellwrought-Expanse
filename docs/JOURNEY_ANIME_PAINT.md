# 远行大陆的日漫材质画法

本篇接在 [方块与葡萄藤](JOURNEY_BLOCK_ART.md) 和 [草皮重做](JOURNEY_TURF.md) 后面：品类、模型、分辨率、季节和铺设规则仍按那两篇，这里只规定**怎么上色**，以及村镇房屋的屋面配色。

![材质对照](screenshots/journey-anime/materials.png)

## 上色规矩

明暗统一由 `tools/anime_paint.py` 给出，各贴图脚本只决定画什么：

- **少数几档平涂**：勾线、暗部、固有色、亮部、高光五档，不撒逐像素噪点。
- **冷影暖光**：暗部往蓝紫偏，亮部往暖黄偏，不靠加黑加白拉明暗。淡色樱花的暗部走粉紫。
- **光从左上来**：石块、砌砖、瓦片、梁柱都是上沿和左沿受光、下沿落影，勾线只有一像素。
- **大块面优先**：先分清色块，再点少量细节；灰泥和草皮对比压得很低，大面积铺开仍然安静。
- **可平铺**：笔画越过贴图边时在对侧补画，叶片不再在方块边上被切断。

| 材料 | 画法 |
| --- | --- |
| 石灰岩、岩石、板岩 | 切面石块（`facets`），石灰岩和板岩压扁成层理 |
| 象牙砖、遗迹刻纹石 | 圆角砌块（`masonry`），少数块带斜光 |
| 灰泥、瓷石 | 三档浅晕染加几笔抹刀痕（`plaster`） |
| 木料 | 流动色带与木结（`grain`）；原木沿用各树种原有的树皮画法，去掉噪点后收档 |
| 屋瓦 | 错缝圆头瓦，瓦面一道弯高光（`scales`） |
| 树叶 | 暗、中、亮三层叶簇由里到外叠放（`foliage`），叶心用同一套色阶 |
| 草皮 | 构图不变，只用 `cel` 收档并分冷暖；雪地不加艳 |
| 花草 | 根部沉进冷影，叶尖和花冠受暖光（`rooted`） |
| 遗迹五种材料 | 仍为 16×16；月纹与灯罩用青色芯光，苔藓从砌块上沿垂下 |

云岫峰林的草皮、松针、松木由 `tools/cloud_peaks.py` 从山地松林改色，跟着一起更新。

## 村镇屋面

![房屋对照，上排原来、下排现在](screenshots/journey-anime/village-houses.png)

灰黑屋面换成彩瓦，和奶油色灰泥、深色木骨拉开。`tools/settlements.py` 的 `recolor_roof` 只在屋檐高度以上，把深板岩换成**同形状**的方块，朝向、半砖、转角属性原样保留：

- 红瓦（`brick_stairs`、`brick_slab`、整块用 `journey_roof_tile`）：人字屋、花园屋、木骨屋。
- 青瓦（`dark_prismarine` 系列）：蓝图 02、石屋。
- 不动：长屋（石堡）、蓝图 01（本来就是青色屋面）。

广场摊棚顶用樱木与白桦半砖拼粉白条纹，小村广场的空花盆种上花。换色放在室内净空计算之后，所以清空范围、接口、石基和地块都和原来一样。遗迹的模板没有改，只换了贴图。

![遗迹与小村广场对照，上排原来、下排现在](screenshots/journey-anime/ruins-and-plaza.png)

以上都是用真实贴图和模板画的软件预览，**不是游戏截图**，光照和细小构件与游戏里有出入。

## 重新生成

```text
python tools/journey_art.py        # 方块、树叶、花草，最后接着画草皮
python tools/journey_tree_art.py   # 原木与叶心，必须在上一条之后
python -c "import sys; sys.path.insert(0,'tools'); import cloud_peaks; cloud_peaks.blocks()"
python tools/wayside_ruins.py
python tools/settlements.py
python tools/audit_settlements.py
python tools/audit_wayside_ruins.py
```

单独重跑 `journey_art.py` 会先去掉叶心、也会改写云岫峰林的素材，所以前三条要连着跑。贴图、房屋模板已提交，普通构建不依赖 Python。已生成的村镇不会换瓦，只有新区块里的才会；贴图改动对旧存档直接生效。
