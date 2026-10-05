package net.onelitefeather.cygnus.common.page;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.metadata.display.AbstractDisplayMeta;
import net.minestom.server.entity.metadata.display.ItemDisplayMeta;
import net.minestom.server.entity.metadata.other.InteractionMeta;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.ItemStack;
import net.minestom.server.utils.chunk.ChunkUtils;
import net.onelitefeather.cygnus.common.Tags;
import net.onelitefeather.cygnus.common.config.GameConfig;
import net.onelitefeather.cygnus.common.page.event.PageExpiredEvent;
import net.onelitefeather.cygnus.common.page.event.PageSpawnedEvent;
import net.onelitefeather.cygnus.common.util.Helper;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Represents a collectible page entity that can be picked up by a player.
 * The entity consists of a visual display and an interaction hitbox to improve pickup detection.
 * <p>
 * The display is lit at full block light instead of following the light level of the block it
 * stands in. Maps are dark by design, and a page rendered at the ambient light level is close to
 * invisible in the rooms players spend most of their time in. The override only brightens the page
 * itself - the room around it stays as dark as it was, and the page is still hidden behind walls.
 * The sky light stays at zero so the brightness does not drift with the time of day.
 * </p>
 * <p>
 * A page lies either on a wall or flat on top of a block, see {@link PageResource#isFloor()}.
 * Where the page and its hit box stand comes from {@link Helper}.
 * </p>
 *
 * @author theEvilReaper
 * @version 1.5.0
 * @since 1.0.0
 */
@SuppressWarnings("java:S3252")
public final class PageEntity extends Entity implements PageCreator, PageProximityTarget {

    private static final float WALL_HIT_BOX_HEIGHT = 1.0f;
    private static final float FLOOR_HIT_BOX_HEIGHT = 0.25f;
    private static final long ADDITION_TIME = 1000L;
    private final Entity hitBox;
    private ItemStack pageItem;
    private int ttlTime;
    private int currentTickTime;
    private long nextTick;
    private boolean send;
    private boolean interactable = true;
    private int initialBlockLight;
    private PageResource resource;

    /**
     * Constructs a new {@link PageEntity}. The page is not part of any instance until {@link #place(Instance)} is called.
     *
     * @param resource  the spot the page stands on
     * @param pageCount the current page count
     */
    PageEntity(PageResource resource, int pageCount) {
        super(EntityType.ITEM_DISPLAY);
        this.resource = resource;
        this.hitBox = new Entity(EntityType.INTERACTION);
        this.pageItem = createPageItem(pageCount);
        this.ttlTime = Helper.calculateOffsetTime(GameConfig.PAGE_TTL_TIME);
        this.initialBlockLight = PageLightUtil.randomInitialBlockLight();

        ItemDisplayMeta itemDisplayMeta = (ItemDisplayMeta) this.getEntityMeta();
        itemDisplayMeta.setItemStack(this.pageItem);
        itemDisplayMeta.setDisplayContext(ItemDisplayMeta.DisplayContext.FIXED);
        itemDisplayMeta.setHeight(1);
        itemDisplayMeta.setBillboardRenderConstraints(AbstractDisplayMeta.BillboardConstraints.FIXED);
        itemDisplayMeta.setWidth(0.1f);
        itemDisplayMeta.setHeight(0.1f);
        itemDisplayMeta.setBrightness(this.initialBlockLight, PageLightUtil.PAGE_SKY_LIGHT);

        this.calculateNextTick();
        this.setAutoViewable(true);
        InteractionMeta interactionMeta = (InteractionMeta) this.hitBox.getEntityMeta();
        interactionMeta.setNotifyAboutChanges(false);
        interactionMeta.setHasNoGravity(true);
        interactionMeta.setInvisible(false);
        interactionMeta.setHasGlowingEffect(true);
        this.applyHitBoxSize(resource);
        interactionMeta.setWidth(1.0f);
        interactionMeta.setResponse(true);
        interactionMeta.setNotifyAboutChanges(true);
        interactionMeta.setHasGlowingEffect(true);
        this.hitBox.setAutoViewable(true);
        this.hitBox.setTag(Tags.PAGE_TAG, this.hitBox.getUuid());
    }

    /**
     * Disables the interaction for the page.
     */
    public void disableInteraction() {
        ItemDisplayMeta itemDisplayMeta = (ItemDisplayMeta) this.getEntityMeta();
        itemDisplayMeta.setItemStack(ItemStack.AIR);
        itemDisplayMeta.setInvisible(true);

        InteractionMeta interactionMeta = (InteractionMeta) this.hitBox.getEntityMeta();
        interactionMeta.setResponse(false);
        interactionMeta.setInvisible(true);

        this.currentTickTime = 0;
        this.nextTick = System.currentTimeMillis() + ADDITION_TIME;
        this.interactable = false;
    }

    /**
     * Takes the page out of play for the given time. It comes back on its current spot afterwards.
     *
     * @param seconds how long the page stays hidden
     */
    void hideFor(int seconds) {
        this.disableInteraction();
        this.ttlTime = seconds;
    }

    /**
     * Updates the item stack for the page.
     *
     * @param pageCount the current page count
     */
    public void updateItemStack(int pageCount) {
        this.pageItem = createPageItem(pageCount);
    }

    /**
     * Enables the interaction for the page.
     * The interaction is only enabled for a specific time.
     */
    public void enableInteraction() {
        this.initialBlockLight = PageLightUtil.randomInitialBlockLight();

        ItemDisplayMeta itemDisplayMeta = (ItemDisplayMeta) this.getEntityMeta();
        itemDisplayMeta.setItemStack(this.pageItem);
        itemDisplayMeta.setInvisible(false);
        itemDisplayMeta.setBrightness(this.initialBlockLight, PageLightUtil.PAGE_SKY_LIGHT);

        InteractionMeta interactionMeta = (InteractionMeta) this.hitBox.getEntityMeta();
        interactionMeta.setResponse(true);
        interactionMeta.setInvisible(false);
        this.ttlTime = Helper.calculateOffsetTime(GameConfig.PAGE_TTL_TIME);
        this.currentTickTime = 0;
        this.calculateNextTick();
        this.send = false;
        this.interactable = true;
    }

    @Override
    public void remove() {
        super.remove();
        this.hitBox.remove();
    }

    @Override
    public CompletableFuture<Void> teleport(Pos position) {
        this.hitBox.teleport(Helper.hitBoxPosition(this.resource));
        return super.teleport(position);
    }

    @Override
    public void tick(long time) {
        if (instance == null || isRemoved() || send || !ChunkUtils.isLoaded(currentChunk)) {
            return;
        }

        if (System.currentTimeMillis() >= nextTick) {
            ++currentTickTime;
            this.calculateNextTick();
            this.updateBrightness();
        }

        if (currentTickTime >= ttlTime) {
            // A page is only out of play while it waits to come back, see hideFor
            if (!this.interactable) {
                this.reappear();
                return;
            }
            this.disableInteraction();
            send = true;
            EventDispatcher.call(new PageExpiredEvent(this));
        }
    }

    /**
     * Brings a hidden page back on its spot and announces it, since only now is it collectible again.
     */
    void reappear() {
        this.enableInteraction();
        EventDispatcher.call(new PageSpawnedEvent(this.getHitBoxUUID(), this.spot(), true));
    }

    /**
     * Updates the brightness of the page based on the elapsed time-to-live.
     */
    private void updateBrightness() {
        ItemDisplayMeta itemDisplayMeta = (ItemDisplayMeta) this.getEntityMeta();
        int targetLight = PageLightUtil.calculateBlockLight(this.initialBlockLight, this.currentTickTime, this.ttlTime);

        if (itemDisplayMeta.getBlockLight() != targetLight) {
            itemDisplayMeta.setBrightness(targetLight, PageLightUtil.PAGE_SKY_LIGHT);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        if (!super.equals(o)) return false;

        PageEntity that = (PageEntity) o;

        return super.equals(that);
    }

    /**
     * Calculates the next tick for the entity.
     * The next tick is the current timestamp plus an offset time.
     */
    private void calculateNextTick() {
        this.nextTick = System.currentTimeMillis() + ADDITION_TIME;
    }

    @Override
    public int hashCode() {
        return super.hashCode();
    }

    /**
     * Returns whether the page can currently be collected.
     * <p>
     * A page that ran out of TTL is hidden and stops responding to interaction until it is put back
     * into play. Anything that points a player at pages - the proximity sound, for one - has to skip
     * those, because from the player's side they are not there.
     * </p>
     *
     * @return {@code true} while the page is visible and collectible
     * @since 2.12.0
     */
    public boolean isInteractable() {
        return this.interactable;
    }

    /**
     * Returns the {@link ItemStack} from the page.
     *
     * @return the page item
     */
    public ItemStack getPageItem() {
        return pageItem;
    }

    /**
     * Returns the {@link UUID} from the hitbox entity.
     *
     * @return the hitbox id
     */
    public UUID getHitBoxUUID() {
        return this.hitBox.getUuid();
    }

    /**
     * Places the page and its hit box into the given instance, on the spot of its resource.
     *
     * @param instance the instance to place the page in
     * @return a future that completes once both entities are in the instance
     */
    public CompletableFuture<Void> place(Instance instance) {
        return CompletableFuture.allOf(
                this.hitBox.setInstance(instance, Helper.hitBoxPosition(this.resource)),
                this.setInstance(instance, Helper.updatePosition(this.resource))
        );
    }

    /**
     * Moves the already placed page to the spot of the given resource.
     *
     * @param resource the spot to move to
     */
    void moveTo(PageResource resource) {
        this.resource = resource;
        // The spot may change between a wall and the floor, and each needs its own hit box
        this.applyHitBoxSize(resource);
        this.teleport(Helper.updatePosition(resource));
    }

    /**
     * Returns the position of the spot the page stands on, which is where it is (or will be, once
     * its placement went through). Unlike {@link #position()} this does not lag behind an
     * asynchronous teleport.
     *
     * @return the position of the current spot
     * @since 2.15.0
     */
    public Pos spot() {
        return Helper.updatePosition(this.resource);
    }

    /**
     * Sizes the hit box for the given spot. A floor page gets a flat box on the top surface, so it
     * does not stand in the room and catch clicks meant for something else.
     *
     * @param resource the spot of the page
     */
    private void applyHitBoxSize(PageResource resource) {
        InteractionMeta interactionMeta = (InteractionMeta) this.hitBox.getEntityMeta();
        interactionMeta.setHeight(resource.isFloor() ? FLOOR_HIT_BOX_HEIGHT : WALL_HIT_BOX_HEIGHT);
    }

    /**
     * Returns the {@link PageResource} the page currently stands on.
     *
     * @return the resource
     */
    PageResource getResource() {
        return this.resource;
    }

    /**
     * Returns the initial block light this page was spawned or re-enabled with.
     *
     * @return the initial block light
     */
    public int getInitialBlockLight() {
        return this.initialBlockLight;
    }

    @Override
    public UUID id() {
        return this.getUuid();
    }

    @Override
    public Pos position() {
        return this.getPosition();
    }

    @Override
    public double remainingTtlRatio() {
        if (this.ttlTime <= 0) {
            return 0.0;
        }
        return Math.clamp(1.0 - ((double) this.currentTickTime / this.ttlTime), 0.0, 1.0);
    }
}
