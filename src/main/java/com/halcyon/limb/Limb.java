package com.halcyon.limb;

/** The four places where something can be missing. */
public enum Limb {
    ARM_L("arm_l"), ARM_R("arm_r"), LEG_L("leg_l"), LEG_R("leg_r");

    /** What its mesh is called. */
    public final String part;

    Limb(String part) {
        this.part = part;
    }

    public boolean leg() {
        return this == LEG_L || this == LEG_R;
    }

    public boolean right() {
        return this == ARM_R || this == LEG_R;
    }

    public static Limb arm(boolean right) {
        return right ? ARM_R : ARM_L;
    }

    /** Where it came from. */
    public static Limb of(Arms.Owner owner) {
        return owner.leg() ? owner.right() ? LEG_R : LEG_L : arm(owner.right());
    }
}
