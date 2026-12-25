package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "EnergyBuy.json")
public class EnergyBuyDef extends BaseDef {
    private int Id;
    private int CurrencyItemId;
    private int CurrencyItemQty;
    private int EnergyValue;
    private int PriceGroup;

    @Override
    public int getId() {
        return Id;
    }
}
