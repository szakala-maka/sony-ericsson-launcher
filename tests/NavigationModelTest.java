package dev.k770.launcher;

public final class NavigationModelTest {
    private static int checks;
    private static void equal(Object expected,Object actual) {checks++; if(!expected.equals(actual))throw new AssertionError("Expected "+expected+", got "+actual);}
    public static void main(String[] args) {
        equal(2,NavigationModel.gridMove(0,-1,0,3,12));
        equal(9,NavigationModel.gridMove(0,0,-1,3,12));
        equal(0,NavigationModel.gridMove(11,1,1,3,12));
        equal(0,NavigationModel.gridMove(0,0,0,0,0));
        for(int count=1;count<=37;count++)for(int i=0;i<count;i++)for(int[] step:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
            int p=NavigationModel.gridMove(i,step[0],step[1],3,count);
            equal(true,p>=0&&p<count);
        }
        equal(true,NavigationModel.matches("Messages","6377"));
        equal(true,NavigationModel.matches("Google Maps","maps"));
        equal(true,NavigationModel.matches("Google Maps","4664"));
        equal(false,NavigationModel.matches("Google Maps","6277"));
        equal(true,NavigationModel.matches("Phone",""));
        equal(true,NavigationModel.matches("Camera","CAM"));
        equal(false,NavigationModel.matches("Camera","111"));
        equal("one/pkg.Activity",NavigationModel.componentId("one","pkg.Activity"));
        equal(false,NavigationModel.componentId("one","A").equals(NavigationModel.componentId("one","B")));
        System.out.println("PASS "+checks+" navigation, search and component identity checks");
    }
}
