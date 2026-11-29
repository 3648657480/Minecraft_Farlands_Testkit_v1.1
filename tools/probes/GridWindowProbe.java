// Probe (not a feature): reproduces the Aquifer grid arithmetic at the int boundary.
// Expectation: int path yields max < min past 2^31; the long reference stays ordered.
public class GridWindowProbe {
  static int grid(int b){ return b >> 4; }
  static int fromGrid(int g,int off){ return (g << 4) + off; }
  static long gridL(long b){ return b >> 4; }
  static long fromGridL(long g,int off){ return (g << 4) + off; }
  public static void main(String[] a){
    for (long bx : new long[]{ 2147483632L, 2147483647L, -2147483648L, 3000000000L }) {
      int minB=(int)bx, maxB=(int)(bx+15);
      int minG=grid(minB-5), maxG=grid(maxB-5)+1;
      int lo=fromGrid(minG,0), hi=fromGrid(maxG,9);
      long minGL=gridL(bx-5), maxGL=gridL(bx+15-5)+1;
      long loL=fromGridL(minGL,0), hiL=fromGridL(maxGL,9);
      System.out.printf("block=%d  int[min=%d max=%d]  long[min=%d max=%d]%n", bx, lo, hi, loL, hiL);
    }
  }
}
