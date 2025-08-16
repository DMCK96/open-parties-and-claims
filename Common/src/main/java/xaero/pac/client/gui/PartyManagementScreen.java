/*
 * Open Parties and Claims - adds chunk claims and player parties to Minecraft
 * Copyright (C) 2022-2025, Xaero <xaero1996@gmail.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of version 3 of the GNU Lesser General Public License
 * (LGPL-3.0-only) as published by the Free Software Foundation.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received copies of the GNU Lesser General Public License
 * and the GNU General Public License along with this program.
 * If not, see <https://www.gnu.org/licenses/>.
 */

package xaero.pac.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.ChatFormatting;
import xaero.pac.OpenPartiesAndClaims;
import xaero.pac.client.command.util.CommandUtil;
import xaero.pac.client.parties.party.IClientParty;
import xaero.pac.client.parties.party.IClientPartyStorage;
import xaero.pac.common.misc.ListFactory;
import xaero.pac.common.server.parties.command.PartyCommandRegister;
import xaero.pac.common.parties.party.member.PartyMemberRank;
import xaero.pac.common.parties.party.member.IPartyMember;
import xaero.pac.common.parties.party.ally.IPartyAlly;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * GUI screen for managing party creation, membership, and administration
 */
public final class PartyManagementScreen extends WidgetListScreen {

	public static final Component PARTY_SYNCING = Component.translatable("gui.xaero_pac_ui_party_syncing");
	public static final Component NO_PARTY_FOUND = Component.translatable("gui.xaero_pac_ui_no_party");
	
	private final BiConsumer<PartyManagementScreen, Button> refreshHandler;
	private Button refreshButton;
	private final boolean shouldWaitForData;

	private PartyManagementScreen(List<WidgetListElement<?>> elements, List<EditBox> tickableBoxes, BiConsumer<PartyManagementScreen, Button> refreshHandler, Screen escape, Screen parent, Component title, boolean shouldWaitForData) {
		super(elements, tickableBoxes, escape, parent, title);
		this.refreshHandler = refreshHandler;
		this.shouldWaitForData = shouldWaitForData;
	}
	
	@Override
	protected void init() {
		super.init();
		addRenderableWidget(refreshButton = Button.builder(Component.translatable("gui.xaero_pac_ui_party_refresh"), b -> refreshHandler.accept(this, b)).bounds(5, 5, 60, 20).build());
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partial) {
		super.render(guiGraphics, mouseX, mouseY, partial);
	}

	@Override
	protected void renderPreDropdown(GuiGraphics guiGraphics, int mouseX, int mouseY, float partial) {
		super.renderPreDropdown(guiGraphics, mouseX, mouseY, partial);
		if(shouldWaitForData){
			IClientPartyStorage<?, ?, ?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
			if(!partyStorage.isLoading())
				refreshButton.onPress();
			else
				guiGraphics.drawCenteredString(font, PARTY_SYNCING, width / 2, height / 6 + 64, -1);
		}
	}

	public final static class Builder {
		
		private final ListFactory listFactory;
		private Screen escape;
		private Screen parent;
		private Component title;
		private boolean shouldWaitForData;
		
		private Builder(ListFactory listFactory) {
			super();
			this.listFactory = listFactory;
		}

		public Builder setDefault() {
			setEscape(null);
			setParent(null);
			setTitle(null);
			setShouldWaitForData(false);
			return this;
		}

		public Builder setEscape(Screen escape) {
			this.escape = escape;
			return this;
		}
		
		public Builder setParent(Screen parent) {
			this.parent = parent;
			return this;
		}
		
		public Builder setTitle(Component title) {
			this.title = title;
			return this;
		}
		
		public Builder setShouldWaitForData(boolean shouldWaitForData) {
			this.shouldWaitForData = shouldWaitForData;
			return this;
		}

		public PartyManagementScreen build() {
			List<WidgetListElement<?>> elements = listFactory.get();
			int elementWidth = 200;
			int elementHeight = 20;
			
			BiConsumer<PartyManagementScreen, Button> refreshHandler = (s,b) -> s.minecraft.setScreen(build());

			Component title = this.title;
			if(title == null)
				title = Component.translatable("gui.xaero_pac_ui_party_management");

			IClientPartyStorage<?, ?, ?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
			
			if(partyStorage.getParty() == null) {
				// No party - show creation controls
				addPartyCreationControls(elements, elementWidth, elementHeight, partyStorage);
			} else {
				// Has party - show comprehensive management interface
				addPartyInfoDisplay(elements, elementWidth, elementHeight, partyStorage);
				addMemberManagementList(elements, elementWidth, elementHeight, partyStorage);
				addOnlinePlayersInviteList(elements, elementWidth, elementHeight, partyStorage);
				addAllyManagementControls(elements, elementWidth, elementHeight, partyStorage);
				addAlliedPartiesList(elements, elementWidth, elementHeight, partyStorage);
			}

			return new PartyManagementScreen(elements, listFactory.get(), refreshHandler, escape, parent, title, shouldWaitForData);
		}

		private void addPartyCreationControls(List<WidgetListElement<?>> elements, int elementWidth, int elementHeight, IClientPartyStorage<?, ?, ?> partyStorage) {
			Minecraft minecraft = Minecraft.getInstance();
			
			// No party found message
			WidgetListElement<?> noPartyMessage = SimpleWidgetListElement.Builder.begin()
				.setW(elementWidth)
				.setH(elementHeight)
				.setMutable(false)
				.setWidgetSupplier((el, xy) -> Button.builder(NO_PARTY_FOUND, b -> {})
					.bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
				.build();
			elements.add(noPartyMessage);
			
			// Create Party Button
			WidgetListElement<?> createPartyButton = SimpleWidgetListElement.Builder.begin()
				.setW(elementWidth)
				.setH(elementHeight)
				.setMutable(true)
				.setWidgetSupplier((el, xy) -> Button.builder(Component.translatable("gui.xaero_pac_ui_party_create"), 
					b -> {
						CommandUtil.sendCommand(minecraft, PartyCommandRegister.COMMAND_PREFIX + " create");
						minecraft.setScreen(build());
					}).bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
				.setTooltip(minecraft.font.split(Component.translatable("gui.xaero_pac_ui_party_create_tooltip"), 200))
				.build();
			elements.add(createPartyButton);
		}

		// Feature 1: Show party name and info
		private void addPartyInfoDisplay(List<WidgetListElement<?>> elements, int elementWidth, int elementHeight, IClientPartyStorage<?, ?, ?> partyStorage) {
			Minecraft minecraft = Minecraft.getInstance();
			IClientParty<?, ?, ?> party = partyStorage.getParty();
			
			// Party name display
			String partyName = party.getDefaultName() != null ? party.getDefaultName() : "Unnamed Party";
			WidgetListElement<?> partyNameDisplay = SimpleWidgetListElement.Builder.begin()
				.setW(elementWidth)
				.setH(elementHeight)
				.setMutable(false)
				.setWidgetSupplier((el, xy) -> Button.builder(Component.translatable("gui.xaero_pac_ui_party_name", partyName), b -> {})
					.bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
				.build();
			elements.add(partyNameDisplay);
			
			// Party owner display
			String ownerName = party.getOwner().getUsername();
			WidgetListElement<?> ownerDisplay = SimpleWidgetListElement.Builder.begin()
				.setW(elementWidth)
				.setH(elementHeight)
				.setMutable(false)
				.setWidgetSupplier((el, xy) -> Button.builder(Component.translatable("gui.xaero_pac_ui_party_owner", ownerName), b -> {})
					.bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
				.build();
			elements.add(ownerDisplay);
			
			// Member count info
			WidgetListElement<?> memberCountDisplay = SimpleWidgetListElement.Builder.begin()
				.setW(elementWidth)
				.setH(elementHeight)
				.setMutable(false)
				.setWidgetSupplier((el, xy) -> Button.builder(Component.translatable("gui.xaero_pac_ui_party_member_count", partyStorage.getUIMemberCount(), partyStorage.getMemberLimit()), b -> {})
					.bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
				.build();
			elements.add(memberCountDisplay);

			// Leave/Destroy Party Button
			boolean isOwner = party.getOwner().getUUID().equals(minecraft.player.getUUID());
			WidgetListElement<?> leavePartyButton = SimpleWidgetListElement.Builder.begin()
				.setW(elementWidth)
				.setH(elementHeight)
				.setMutable(true)
				.setWidgetSupplier((el, xy) -> Button.builder(Component.translatable(isOwner ? "gui.xaero_pac_ui_party_destroy" : "gui.xaero_pac_ui_party_leave"), 
					b -> {
						minecraft.setScreen(new ConfirmScreen(result -> {
							if(result) {
								if(isOwner) {
									CommandUtil.sendCommand(minecraft, PartyCommandRegister.COMMAND_PREFIX + " destroy confirm");
								} else {
									CommandUtil.sendCommand(minecraft, PartyCommandRegister.COMMAND_PREFIX + " leave");
								}
							}
							minecraft.setScreen(build());
						}, 
						Component.translatable(isOwner ? "gui.xaero_pac_ui_party_destroy_confirm1" : "gui.xaero_pac_ui_party_leave_confirm1"),
						Component.translatable(isOwner ? "gui.xaero_pac_ui_party_destroy_confirm2" : "gui.xaero_pac_ui_party_leave_confirm2")));
					}).bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
				.setTooltip(minecraft.font.split(Component.translatable(isOwner ? "gui.xaero_pac_ui_party_destroy_tooltip" : "gui.xaero_pac_ui_party_leave_tooltip"), 200))
				.build();
			elements.add(leavePartyButton);
		}

		// Feature 2: Show member list with promote and kick buttons
		private void addMemberManagementList(List<WidgetListElement<?>> elements, int elementWidth, int elementHeight, IClientPartyStorage<?, ?, ?> partyStorage) {
			Minecraft minecraft = Minecraft.getInstance();
			IClientParty<?, ?, ?> party = partyStorage.getParty();
			boolean isOwnerOrMod = party.getOwner().getUUID().equals(minecraft.player.getUUID());
			
			// Members list header
			WidgetListElement<?> membersHeader = SimpleWidgetListElement.Builder.begin()
				.setW(elementWidth)
				.setH(elementHeight)
				.setMutable(false)
				.setWidgetSupplier((el, xy) -> Button.builder(Component.translatable("gui.xaero_pac_ui_party_members_list"), b -> {})
					.bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
				.build();
			elements.add(membersHeader);
			
			// Add each member with their rank and controls
			party.getTypedMemberInfoStream().forEach(member -> {
				String memberName = member.getUsername();
				PartyMemberRank rank = member.getRank();
				UUID memberUuid = member.getUUID();
				
				// Member display with rank color
				MutableComponent memberText = Component.literal(memberName + " - ");
				memberText.append(Component.translatable("gui.xaero_pac_ui_party_rank_" + rank.name().toLowerCase()).withStyle(rank.getColor()));
				
				// Member name and rank display
				WidgetListElement<?> memberDisplay = SimpleWidgetListElement.Builder.begin()
					.setW(elementWidth)
					.setH(elementHeight)
					.setMutable(false)
					.setWidgetSupplier((el, xy) -> Button.builder(memberText, b -> {})
						.bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
					.build();
				elements.add(memberDisplay);
				
				// Skip the current player and owner for admin controls
				boolean canManage = isOwnerOrMod && !memberUuid.equals(minecraft.player.getUUID()) && !memberUuid.equals(party.getOwner().getUUID());
				
				if(canManage) {
					// Promote button
					PartyMemberRank nextRank = getNextRank(rank);
					if(nextRank != null) {
						WidgetListElement<?> promoteButton = SimpleWidgetListElement.Builder.begin()
							.setW(elementWidth / 2 - 5)
							.setH(elementHeight)
							.setMutable(true)
							.setWidgetSupplier((el, xy) -> Button.builder(Component.literal("↑ Promote to " + nextRank.name().toLowerCase()), b -> {
								CommandUtil.sendCommand(minecraft, PartyCommandRegister.COMMAND_PREFIX + " member rank " + memberName + " " + nextRank.name().toLowerCase());
								minecraft.setScreen(build());
							}).bounds(xy.getX(), xy.getY(), elementWidth / 2 - 5, elementHeight).build())
							.build();
						elements.add(promoteButton);
					}
					
					// Kick button
					WidgetListElement<?> kickButton = SimpleWidgetListElement.Builder.begin()
						.setW(elementWidth / 2 - 5)
						.setH(elementHeight)
						.setMutable(true)
						.setWidgetSupplier((el, xy) -> Button.builder(Component.literal("✗ Kick").withStyle(ChatFormatting.RED), b -> {
							minecraft.setScreen(new ConfirmScreen(result -> {
								if(result) {
									CommandUtil.sendCommand(minecraft, PartyCommandRegister.COMMAND_PREFIX + " member kick " + memberName);
								}
								minecraft.setScreen(build());
							}, 
							Component.translatable("gui.xaero_pac_ui_party_kick_confirm1", memberName),
							Component.translatable("gui.xaero_pac_ui_party_kick_confirm2")));
						}).bounds(xy.getX(), xy.getY(), elementWidth / 2 - 5, elementHeight).build())
						.build();
					elements.add(kickButton);
				}
			});
		}

		// Feature 3: Show online users with invite buttons
		private void addOnlinePlayersInviteList(List<WidgetListElement<?>> elements, int elementWidth, int elementHeight, IClientPartyStorage<?, ?, ?> partyStorage) {
			Minecraft minecraft = Minecraft.getInstance();
			IClientParty<?, ?, ?> party = partyStorage.getParty();
			boolean canInvite = party.getOwner().getUUID().equals(minecraft.player.getUUID());
			
			if(!canInvite) return; // Only party owner can invite
			
			// Online players header
			WidgetListElement<?> onlinePlayersHeader = SimpleWidgetListElement.Builder.begin()
				.setW(elementWidth)
				.setH(elementHeight)
				.setMutable(false)
				.setWidgetSupplier((el, xy) -> Button.builder(Component.translatable("gui.xaero_pac_ui_party_online_players"), b -> {})
					.bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
				.build();
			elements.add(onlinePlayersHeader);
			
			// Get online players that are not already in the party
			Set<UUID> partyMemberUuids = party.getTypedMemberInfoStream()
				.map(member -> member.getUUID())
				.collect(Collectors.toSet());
			
			if(minecraft.getConnection() != null) {
				minecraft.getConnection().getOnlinePlayers().stream()
					.filter(playerInfo -> !partyMemberUuids.contains(playerInfo.getProfile().getId()))
					.filter(playerInfo -> !playerInfo.getProfile().getId().equals(minecraft.player.getUUID()))
					.forEach(playerInfo -> {
						String playerName = playerInfo.getProfile().getName();
						
						// Player name display
						WidgetListElement<?> playerDisplay = SimpleWidgetListElement.Builder.begin()
							.setW(elementWidth)
							.setH(elementHeight)
							.setMutable(false)
							.setWidgetSupplier((el, xy) -> Button.builder(Component.literal(playerName), b -> {})
								.bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
							.build();
						elements.add(playerDisplay);
						
						// Invite button
						WidgetListElement<?> inviteButton = SimpleWidgetListElement.Builder.begin()
							.setW(elementWidth)
							.setH(elementHeight)
							.setMutable(true)
							.setWidgetSupplier((el, xy) -> Button.builder(Component.literal("Invite " + playerName), b -> {
								CommandUtil.sendCommand(minecraft, PartyCommandRegister.COMMAND_PREFIX + " member invite " + playerName);
								minecraft.setScreen(build());
							}).bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
							.build();
						elements.add(inviteButton);
					});
			}
		}

		// Feature 4: Text field to ally with another party
		private void addAllyManagementControls(List<WidgetListElement<?>> elements, int elementWidth, int elementHeight, IClientPartyStorage<?, ?, ?> partyStorage) {
			Minecraft minecraft = Minecraft.getInstance();
			IClientParty<?, ?, ?> party = partyStorage.getParty();
			boolean isOwner = party.getOwner().getUUID().equals(minecraft.player.getUUID());
			
			if(!isOwner) return; // Only party owner can manage allies
			
			// Ally management header
			WidgetListElement<?> allyHeader = SimpleWidgetListElement.Builder.begin()
				.setW(elementWidth)
				.setH(elementHeight)
				.setMutable(false)
				.setWidgetSupplier((el, xy) -> Button.builder(Component.translatable("gui.xaero_pac_ui_party_ally_management"), b -> {})
					.bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
				.build();
			elements.add(allyHeader);
			
			// Ally with another party text field
			WidgetListElement<?> allyPartyWidget = TextWidgetListElement.Builder.begin()
				.setW(elementWidth)
				.setH(elementHeight)
				.setTitle(Component.translatable("gui.xaero_pac_ui_party_ally_with"))
				.setTooltip(minecraft.font.split(Component.translatable("gui.xaero_pac_ui_party_ally_with_tooltip"), 200))
				.setMutable(true)
				.setStartValue("")
				.setFilter(s -> s != null && !s.trim().isEmpty())
				.setValidator(s -> s != null && s.trim().length() > 0 && s.trim().length() <= 16)
				.setResponder((el, ownerName) -> {
					CommandUtil.sendCommand(minecraft, PartyCommandRegister.COMMAND_PREFIX + " ally " + ownerName.trim());
					el.clearBox();
					minecraft.setScreen(build());
				})
				.setMaxLength(16)
				.setBoxWidth(100)
				.build();
			elements.add(allyPartyWidget);
		}

		// Feature 5: List of allied parties with remove buttons
		private void addAlliedPartiesList(List<WidgetListElement<?>> elements, int elementWidth, int elementHeight, IClientPartyStorage<?, ?, ?> partyStorage) {
			Minecraft minecraft = Minecraft.getInstance();
			IClientParty<?, ?, ?> party = partyStorage.getParty();
			boolean isOwner = party.getOwner().getUUID().equals(minecraft.player.getUUID());
			
			// Allied parties header
			WidgetListElement<?> alliesHeader = SimpleWidgetListElement.Builder.begin()
				.setW(elementWidth)
				.setH(elementHeight)
				.setMutable(false)
				.setWidgetSupplier((el, xy) -> Button.builder(Component.translatable("gui.xaero_pac_ui_party_allied_parties"), b -> {})
					.bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
				.build();
			elements.add(alliesHeader);
			
			// Add each allied party
			party.getTypedAllyPartiesStream().forEach(ally -> {
				String allyOwnerName = partyStorage.getAllyInfoStorage().get(ally.getPartyId()) != null ? 
					partyStorage.getAllyInfoStorage().get(ally.getPartyId()).getAllyDefaultName() : "Unknown";
				
				// Allied party display
				WidgetListElement<?> allyDisplay = SimpleWidgetListElement.Builder.begin()
					.setW(elementWidth)
					.setH(elementHeight)
					.setMutable(false)
					.setWidgetSupplier((el, xy) -> Button.builder(Component.literal("Allied with: " + allyOwnerName), b -> {})
						.bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
					.build();
				elements.add(allyDisplay);
				
				if(isOwner) {
					// Remove alliance button
					WidgetListElement<?> removeButton = SimpleWidgetListElement.Builder.begin()
						.setW(elementWidth)
						.setH(elementHeight)
						.setMutable(true)
						.setWidgetSupplier((el, xy) -> Button.builder(Component.literal("✗ Remove Alliance").withStyle(ChatFormatting.RED), b -> {
							minecraft.setScreen(new ConfirmScreen(result -> {
								if(result) {
									CommandUtil.sendCommand(minecraft, PartyCommandRegister.COMMAND_PREFIX + " ally remove " + allyOwnerName);
								}
								minecraft.setScreen(build());
							}, 
							Component.translatable("gui.xaero_pac_ui_party_unally_confirm1", allyOwnerName),
							Component.translatable("gui.xaero_pac_ui_party_unally_confirm2")));
						}).bounds(xy.getX(), xy.getY(), elementWidth, elementHeight).build())
						.build();
					elements.add(removeButton);
				}
			});
		}

		private PartyMemberRank getNextRank(PartyMemberRank currentRank) {
			switch(currentRank) {
				case MEMBER:
					return PartyMemberRank.MODERATOR;
				case MODERATOR:
					return PartyMemberRank.ADMIN;
				case ADMIN:
					return null; // Can't promote beyond admin
				default:
					return null;
			}
		}

		public static Builder begin(ListFactory listFactory) {
			return new Builder(listFactory).setDefault();
		}
		
	}
	
	public static PartyManagementScreen create(Screen escape, Screen parent) {
		return Builder.begin(ArrayList::new)
			.setEscape(escape)
			.setParent(parent)
			.build();
	}

}
