# 冰川与原版冻结

这版把三种地貌整合到同一片极寒区域，气候参数仍按互不重复的原版格点分配：

| 地貌 | 注册 ID | 地理关系 |
| --- | --- | --- |
| 山谷冰川 | `logos_dimension:cloudsea_frost_spires` | 内陆山地，宽大冰舌夹在覆雪岩壁中，局部有裂隙与冰内融水洞 |
| 极境冰原 | `logos_dimension:glacier_icefield` | 低起伏开阔雪原、裸露浅蓝冰面与少量冰封融水湖，连接山地与海岸 |
| 破碎冰海 | `logos_dimension:glacier_coast` | 较低的冰架、冰舌前缘、海湾与崩落冰块，保留海面与浮冰空间 |

## 地形和材质

全部使用原版 `minecraft:noise`、`minecraft:multi_noise`、密度函数、表面规则与 Feature；没有 Java 地形生成器。三种地貌内部连续混合，只在整个冰川区域的外边缘减弱，不在地貌之间制造深沟接缝。深处保留原版洞穴、含水层，不添加矿物、生物或建筑。

- 冰原以平静、开阔的雪地与冰面为主，只有局部受拉伸区域产生裂隙。
- 山谷中心低而宽，两侧岩壁抬高，覆雪岩脊与冰舌区分。冰内洞穴沿低频流线形成，洞顶保留冰体。
- 海岸降低冰架高度，留出海湾与浮冰空间，取消先前贯穿视野的高直墙。
- 四种冰统一为接近参考照片的浅青蓝，气泡、裂纹和流光区分材质；不再用深浅蓝色块切割同一片冰体。
- 积雪使用独立的原版雪层与雪方块；边缘从一层薄雪渐增至三层、六层，厚雪堆才使用整块雪。取消铺满冰面的二次覆雪，保留较大面积清透冰面。

| 材料 | 外观 | 行为 |
| --- | --- | --- |
| 冰川冰 `glacial_ice` | 清透浅蓝切面、断续高光与细裂纹 | 原版冰 |
| 气泡冰 `stratified_ice` | 浅蓝冰内少量白色气泡；保留旧 ID 供存档使用 | 原版冰 |
| 澄蓝冰 `deep_glacial_ice` | 略深的浅青蓝与细裂纹，用在裂隙深处，色差保持很小 | 原版冰 |
| 魔冰 `magic_ice` | 同样透明，内部有缓慢蓝紫流光，微光等级 2 | 原版冰，另有动画和微光 |
| 冰碛岩 `glacial_till` | 深灰、碎屑状岩石，形成岩壁与冰底 | 普通石质方块 |

四种新增冰全部继承 `IceBlock`，摩擦 0.98、硬度 0.5、随机刻融化、非精准采集破坏后按原版条件变水、精准采集获得自身。普通采集不直接掉冰。强方块光源会融化冰，太阳光不替代方块光。原版浮冰和蓝冰仍保留各自原版行为。

贴图由代码绘制，每帧 16×16；三种普通冰使用半透明渲染，魔冰为 16 帧、每帧四刻并插值。不画方块边框或厚重石纹。冰模型关闭额外的 AO 和朝向压暗，仍使用实际环境光照，不自发光、不使用全亮渲染；魔冰本身的两级微光保留。不同新增冰材之间剔除内部面，避免大冰体内重复绘制透明面；没有方块实体或逐块特效。

生成脚本：`tools/glacier.py`、`tools/glacier_terrain.py`、`tools/glacier_materials.py`；输出资源随模组内置，普通构建不用运行 Python。

### 美术参考

- [Terralith 的冰川峡谷](https://github.com/Stardust-Labs-MC/Terralith/blob/1.20/data/terralith/worldgen/biome/glacial_chasm.json)：参考局部冰峡与冰壁细节的设计方向，不复制其代码或美术资源。
- [NASA 的南极航拍](https://science.nasa.gov/earth/earth-observatory/antarctica-from-above-2/)与[南极冰架](https://science.nasa.gov/earth/earth-observatory/antarcticas-changing-larsen-ice-shelf-89588/)：参考连片冰体、断崖、裂隙和开阔留白。
- [美国国家公园管理局的冰川构造资料](https://www.nps.gov/glba/learn/nature/anatomy-of-a-glacier.htm)：参考 U 形谷、裂隙、冰瀑及侧碛/中碛的地理关系。

## 冻结

按维护者最后确认的方案，取消温度值、温度条、自定义寒冷/冻伤效果及饥饿和回血倍率。

服务端只在远行大陆 `logos_dimension:glacial_biomes` 标签的群系中，为没有保暖措施的生存玩家累积**原版冻结**。默认标签包含以上三种冰川地貌，不扩大到其他下雪群系。原版自身负责约七秒冻透、屏幕冰霜、减速和冻透后每两秒一点生命值的冻结伤害。不伪造身处细雪的碰撞状态，不另算一份冻伤伤害。离开冰川按原版消霜。

免寒方式：

1. 任意一件皮革装备即可。直接使用原版 `canFreeze()` 和 `minecraft:freeze_immune_wearables` 判定，铁甲和背包里的皮甲无效。穿上后现有冰霜按原版逐渐消退。
2. 自己或同维度两格内的玩家实际执行火元素节点，获得五秒余温，立即清除冻结。同一条术式的重复、延迟、命中回调不会无限续期；新的一次施法可以刷新。仅编译、蓄力、非火术式或未执行的火分支不触发。
3. Logos 法术护盾仍有吸收值期间免寒；护盾耗尽即失效，拿着普通盾牌无效。
4. 距热源方块盒子两格以内免寒。保护生效时在原版冻伤检查前清霜，避免仍挨一跳冻伤。火焰和岩浆中的玩家也不继续冻结。

热源在 `logos_dimension:glacier_heat_sources` 方块标签里：火、灵魂火、岩浆、岩浆块、火把、灯笼、点燃的炉子/营火/蜡烛/红石灯、南瓜灯、荧石和菌光体。带 `lit` 属性的方块必须点燃才供暖。扫描每半秒一次，跨方块移动时提前刷新，不加载未生成区块。此短期余温与热源缓存无需额外客户端数据包。

创造和旁观模式不累积冰川冻结；其他维度和普通细雪的原有机制保持原样。

## 定位与测试

新增地形只影响新生成的区块。旧区块中已有冰川群系会立即启用冻结玩法，但不会自动替换旧地形。

```mcfunction
/execute in logos_dimension:cloudsea run locate biome logos_dimension:cloudsea_frost_spires
/execute in logos_dimension:cloudsea run locate biome logos_dimension:glacier_icefield
/execute in logos_dimension:cloudsea run locate biome logos_dimension:glacier_coast
/give @s logos_dimension:magic_ice
```

单元：`GlacierDataTest`、`FeatureOrderTest`、`NativeDataPolicyTest`。客户端场景 `-PldTest=glacier -PldTestHeadless` 分开截图自然冰架与人工透明材质样板。

世界：`-PdimensionTests=logos_dimension:glacier_*`，覆盖原版冻结与伤害、四种单件皮革、铁甲、热源距离与点燃状态、护盾耗尽、真实火元素施法与两格范围/五秒期限、离开冰原消霜，以及自然冰川生成。

实际执行结果与尚未验证的客户端范围记在 `VERIFICATION.md`。
