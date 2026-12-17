import json,sys
ID={'Wheat':'WHEAT','Seeds':'SEEDS','Carrot':'CARROT_ITEM','Potato':'POTATO_ITEM','Pumpkin':'PUMPKIN','Melon Slice':'MELON','Brown Mushroom':'BROWN_MUSHROOM','Red Mushroom':'RED_MUSHROOM','Cocoa Beans':'INK_SACK:3','Cactus':'CACTUS','Sugar Cane':'SUGAR_CANE','Raw Chicken':'RAW_CHICKEN','Feather':'FEATHER','Raw Beef':'RAW_BEEF','Leather':'LEATHER','Raw Porkchop':'PORK','Raw Mutton':'MUTTON','White Wool':'WOOL','Raw Rabbit':'RABBIT','Rabbit\'s Foot':'RABBIT_FOOT','Rabbit Hide':'RABBIT_HIDE','Nether Wart':'NETHER_STALK','Cobblestone':'COBBLESTONE','Coal':'COAL','Iron Ore':'IRON_ORE','Gold Ore':'GOLD_ORE','Diamond':'DIAMOND','Lapis Lazuli':'INK_SACK:4','Emerald':'EMERALD','Redstone Dust':'REDSTONE','Nether Quartz':'QUARTZ','Obsidian':'OBSIDIAN','Glowstone Dust':'GLOWSTONE_DUST','Gravel':'GRAVEL','Ice':'ICE','Sand':'SAND','End Stone':'ENDER_STONE','Mithril':'MITHRIL_ORE','Hard Stone':'HARD_STONE','Mycelium':'MYCEL','Red Sand':'SAND:1','Snowball':'SNOW_BALL','Rotten Flesh':'ROTTEN_FLESH','Poisonous Potato':'POISONOUS_POTATO','Bone':'BONE','String':'STRING','Spider Eye':'SPIDER_EYE','Gunpowder':'SULPHUR','Ender Pearl':'ENDER_PEARL','Ghast Tear':'GHAST_TEAR','Slimeball':'SLIME_BALL','Blaze Rod':'BLAZE_ROD','Magma Cream':'MAGMA_CREAM','Hemovibe':'HEMOVIBE','Iron Ingot':'IRON_INGOT','Gold Ingot':'GOLD_INGOT','Enchanted Ender Pearl':'ENCHANTED_ENDER_PEARL','Oak Log':'LOG','Spruce Log':'LOG:1','Birch Log':'LOG:2','Jungle Log':'LOG:3','Acacia Log':'LOG_2','Dark Oak Log':'LOG_2:1','Dandelion':'YELLOW_FLOWER','Poppy':'RED_ROSE','Allium':'RED_ROSE:2','Azure Bluet':'RED_ROSE:3','Blue Orchid':'RED_ROSE:1','Oxeye Daisy':'RED_ROSE:8','Red Tulip':'RED_ROSE:4','Orange Tulip':'RED_ROSE:5','White Tulip':'RED_ROSE:6','Pink Tulip':'RED_ROSE:7','Lilac':'DOUBLE_PLANT:1','Peony':'DOUBLE_PLANT:5','Rose Bush':'DOUBLE_PLANT:4','Raw Cod':'RAW_FISH','Raw Salmon':'RAW_FISH:1','Pufferfish':'RAW_FISH:3','Tropical Fish':'RAW_FISH:2','Prismarine Crystals':'PRISMARINE_CRYSTALS','Prismarine Shard':'PRISMARINE_SHARD','Sponge':'SPONGE','Clay Ball':'CLAY_BALL','Lily Pad':'WATER_LILY','Ink Sac':'INK_SACK','Copper Ingot':'COPPER_INGOT'}
out=[]
for line in open(sys.argv[1]):
    name,drops,stats=[s.strip() for s in line.split('::')]
    d=[]
    for part in [p.strip() for p in drops.split('|') if p.strip()]:
        n,a=part.rsplit(' ',1); d.append({'id':ID[n],'avg':float(a)})
    t=[];s=[]
    for st in stats.split():
        a,b=st.split('/'); t.append(float(a)); s.append(int(b))
    out.append({'name':name,'tba':t,'storage':s,'drops':d})
json.dump({'source':'Hypixel SkyBlock Wiki Module:Minion/Data (read 2026-11-28; 0.28 minions read 2026-12-17); one harvest = 2 actions','minions':out},open(sys.argv[2],'w'),indent=0)
print(len(out))
