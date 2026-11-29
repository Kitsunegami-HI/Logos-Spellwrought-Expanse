package dev.logos.dimension.ultimate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 一位同伴的奥义（docs/ULTIMATES.md）：写在她的档案 {@link dev.logos.dimension.companion.CompanionDef#ultimate} 里。
 * 名字是 {@code ultimate.logos_dimension.<同伴>.name}；发动、接力、缺魔时她说的话是
 * {@code line.logos_dimension.<同伴>.ultimate_cast}、{@code ultimate_relay}、{@code ultimate_no_mana}。
 * 画面（客户端那一半）写在她的 {@code CompanionStyle#ultimate}。
 *
 * <p>新写法（docs/ULTIMATES.md 第三节「亮相」）只有一版：用三个参数的构造，单人奥义和连携里的每一位都演同一段——几秒的亮相，
 * 镜头交还以后在玩家视角里出手。四个参数的构造和 {@link #condensed(UltimateChain.Stage)} 是旧写法留下的：还没重做的同伴在连携里
 * 第二位起演缩短版（最长 {@link #MAX_CONDENSED} 刻），重做时改成三个参数。
 *
 * @param cooldown  冷却（刻）。记在主人身上（{@link UltimateCooldowns}），收回再叫也不清
 * @param mana      基准耗魔（主人的 Logos 魔力）；连携里第几段打几折见 {@link UltimateChain#manaFactor}
 * @param script    每次发动新开一段
 * @param condensed 旧写法的缩短版；新写法和 {@code script} 是同一个
 */
public record UltimateDef(int cooldown, int mana, Supplier<? extends UltimateScript> script, Supplier<? extends UltimateScript> condensed) {
    /** 亮相（过场）最长多少刻（5 秒）。一个看得清的姿势一般 40–70 刻就够，不用凑满。 */
    public static final int MAX_POSE = 100;
    /** 交还镜头（从她身上平滑地滑回玩家视角）一般用几刻，算在亮相里。 */
    public static final int HANDOFF = 16;
    /** 亮相以后在玩家视角里出手的那一段最长多少刻（5.5 秒，和旧写法的完整版一样长：她原来那一段可以原样接在亮相后面）。 */
    public static final int MAX_AFTER = 110;
    /** 旧写法完整版最长多少刻（5.5 秒）。玩家的最后一击不受这个限制。 */
    public static final int MAX_FULL = 110;
    /** 旧写法缩短版最长多少刻（约 2 秒）。 */
    public static final int MAX_CONDENSED = 44;

    /** 新写法：只有一版，连携里每一位都演它。 */
    public UltimateDef(int cooldown, int mana, Supplier<? extends UltimateScript> script) {
        this(cooldown, mana, script, script);
    }

    /**
     * 照新写法检查一段同伴的奥义：亮相在 {@link #HANDOFF}–{@link #MAX_POSE} 刻之间；出手在亮相以后（伤害在镜头交还以后）、演完以前；
     * 亮相以后那一段不超过 {@link #MAX_AFTER} 刻。返回不合规矩的地方，空表是没问题。她自己的单元测试里用。
     */
    public static List<String> problems(UltimateScript s) {
        List<String> out = new ArrayList<>();
        int pose = s.pose(), length = s.length(), impact = s.impact();
        if (pose < HANDOFF || pose > MAX_POSE) out.add("亮相 " + pose + " 刻，要在 " + HANDOFF + "–" + MAX_POSE + " 刻之间");
        if (impact < pose) out.add("第 " + impact + " 刻出手，还在亮相里（" + pose + " 刻）：伤害要在镜头交还以后");
        if (impact >= length) out.add("第 " + impact + " 刻出手，演完（" + length + " 刻）以后才到");
        if (length - pose > MAX_AFTER) out.add("亮相以后还演 " + (length - pose) + " 刻，最多 " + MAX_AFTER);
        return out;
    }

    /** 旧写法：第 {@code stage} 段演缩短版（连携里第二位起，玩家的最后一击总是完整的）。新写法两版是同一个，看不看都一样。 */
    public static boolean condensed(UltimateChain.Stage stage) {
        return !stage.finisher() && stage.index() >= 1;
    }

    /** 新开一段第 {@code stage} 段该演的那一版。 */
    public UltimateScript script(UltimateChain.Stage stage) {
        return (condensed(stage) ? condensed : script).get();
    }
}
