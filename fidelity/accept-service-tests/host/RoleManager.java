package android.app.role;

public final class RoleManager {
    public boolean available = true;
    public volatile boolean held = true;

    public boolean isRoleAvailable(String role) {
        return "android.app.role.CALL_SCREENING".equals(role) && available;
    }
    public boolean isRoleHeld(String role) { return isRoleAvailable(role) && held; }
}
