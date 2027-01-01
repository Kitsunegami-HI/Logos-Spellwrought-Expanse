package dev.logos.dimension.wind;

/**
 * 长风平原的风：终年朝一个方向吹，阵风像浪头一样一道道从上风推向下风。
 *
 * <p>别处的风向跟着 {@link WindField} 慢慢转；这里固定朝东（+X），和草簇模型画定的倒伏方向一致
 * （{@code tools/changfeng_grass_art.py}），强弱仍取 {@link WindField}。纯函数，不做同步。
 */
public final class ChangfengWind {
    /** 两道阵风浪头相隔的格数。 */
    public static final double LENGTH=96;
    /** 浪头每刻前进的格数（约每秒十格）。 */
    public static final double SPEED=.48;
    /** 同一地点两道浪头相隔的刻数。 */
    public static final int PERIOD=200;
    /** 长风不歇：再弱也有这么大。 */
    public static final float FLOOR=.45f;

    private ChangfengWind(){}

    /** 某处此刻离浪头多近，0（两道浪头之间）到 1（浪头正中）。浪头横向略有弯曲，不是一堵直墙。 */
    public static double gust(double x,double z,double gameTime){
        // 先对周期取余再算，世界时间很大时也不丢精度。
        double time=gameTime-Math.floor(gameTime/PERIOD)*PERIOD;
        double bend=9*Math.sin(z/41)+5*Math.sin(z/17+1.3);
        double phase=(x+bend-SPEED*time)/LENGTH;
        double wave=.5+.5*Math.cos(Math.PI*2*phase);
        return wave*wave*wave;
    }

    /** 平原上的风力：整体强弱取风场并垫高下限。 */
    public static float strength(WindField.Wind wind){return Math.max(FLOOR,wind.strength());}
}
