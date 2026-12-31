package com.halcyon.compat;

import com.halcyon.lift.Lift;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.JadeIds;
import snownee.jade.api.WailaPlugin;

/** Takes the health bar out of Jade's box in the Annex. Jade finds this by its annotation, and nothing else may load it. */
@WailaPlugin
public class JadeHealth implements IWailaPlugin {
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.addTooltipCollectedCallback((box, accessor) -> {
            if (Lift.below(accessor.getLevel())) box.getTooltip().remove(JadeIds.MC_ENTITY_HEALTH);
        });
    }
}
