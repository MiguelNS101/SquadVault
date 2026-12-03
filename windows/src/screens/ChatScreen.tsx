import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  AtSign,
  Calendar,
  Check,
  Copy,
  Key,
  Lock,
  Maximize2,
  MessageSquare,
  QrCode,
  Send,
  Shield,
  Users,
} from 'lucide-react';
import { SchedulingEngine } from '../domain/schedulingEngine';
import { formatBrlCents } from '../domain/settlementEngine';
import { WishlistEngine } from '../domain/wishlistEngine';
import { useSquadVault } from '../store/useSquadVault';
import {
  CHAT_CATEGORY_LABELS,
  type ChatCategory,
  type ChatMessage,
  type RsvpStatus,
  firstName,
  getAllFamilyMembers,
  getMemberSnapshot,
  parseChatCardType,
  parseChatCategory,
  parseCrowdfundStatus,
  parseDiscordConfig,
  parseQueueStatus,
  parseRsvpStatus,
  parseTwoFactorStatus,
  tsToMillis,
} from '../types/models';
import {
  EmptyModuleState,
  FilterChip,
  PlayerAvatar,
  RichChatText,
  SquadBottomSheet,
  SquadSearchBar,
  StatusPill,
} from '../components/Common';
import { PixQrModal } from '../components/PixQrModal';
import { hexToRgba } from '../theme/themes';

const QUICK_REACTIONS = ['🔥', '👍', '😂', '🎮'];

function formatHHmm(ms: number | null): string {
  if (!ms) return '';
  const d = new Date(ms);
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

export const ChatScreen: React.FC<{
  onCreateFamily: () => void;
  onOpenDiscordSettings: () => void;
  compactMode?: boolean;
}> = ({ onCreateFamily, onOpenDiscordSettings, compactMode = false }) => {
  const { state, actions } = useSquadVault();
  const [categoryFilter, setCategoryFilter] = useState<'ALL' | ChatCategory>('ALL');
  const [searchText, setSearchText] = useState('');
  const [draft, setDraft] = useState('');
  const [openReactionMsgId, setOpenReactionMsgId] = useState<string | null>(null);
  const [pixModal, setPixModal] = useState<{
    recipientName: string;
    pixKey: string;
    pixCity: string;
    amountCents: number;
    description: string;
    onConfirmPaid: () => void;
  } | null>(null);

  const feedRef = useRef<HTMLDivElement | null>(null);
  const inputRef = useRef<HTMLTextAreaElement | null>(null);
  const family = state.activeFamily;
  const uid = state.currentUserId;

  useEffect(() => {
    if (family) {
      actions.markChatReadNow().catch(() => {});
    }
  }, [family?.id, state.live.chatMessages.length]);

  const filteredMessages = useMemo(() => {
    return state.live.chatMessages.filter((m) => {
      if (!compactMode && categoryFilter !== 'ALL' && parseChatCategory(m.category) !== categoryFilter) {
        return false;
      }
      if (!compactMode && searchText.trim()) {
        const q = searchText.trim().toLowerCase();
        if (!m.text.toLowerCase().includes(q)) return false;
      }
      return true;
    });
  }, [state.live.chatMessages, categoryFilter, searchText, compactMode]);

  useEffect(() => {
    if (feedRef.current) {
      feedRef.current.scrollTop = feedRef.current.scrollHeight;
    }
  }, [filteredMessages.length]);

  if (!family) {
    return (
      <div className="p-6">
        <EmptyModuleState
          icon={MessageSquare}
          title="Nenhuma família ativa"
          subtitle="Crie ou entre em uma família para conversar com o squad e interagir com cards ao vivo."
          ctaLabel="Criar Família"
          onCta={onCreateFamily}
        />
      </div>
    );
  }

  const discordCfg = parseDiscordConfig(family.discordConfig);
  const discordActive = discordCfg.enabled && Boolean(discordCfg.webhookUrl.trim());
  const members = getAllFamilyMembers(family);

  const handleSend = async () => {
    const clean = draft.trim();
    if (!clean) return;
    setDraft('');
    await actions.sendChatMessage(clean);
  };

  const insertMention = (handle: string) => {
    const cleanHandle = handle.startsWith('@') ? handle : `@${handle}`;
    setDraft((prev) => `${prev}${prev && !prev.endsWith(' ') ? ' ' : ''}${cleanHandle} `);
    inputRef.current?.focus();
  };

  return (
    <div className="flex h-full min-h-0 flex-1 overflow-hidden">
      {/* Main Chat Column */}
      <div className="flex min-h-0 min-w-0 flex-1 flex-col">
        {/* Desktop Filter Bar (hidden in compact QuickChat drawer mode) */}
        {!compactMode && (
          <div
            className="flex shrink-0 flex-wrap items-center justify-between gap-2.5 px-5 py-3"
            style={{
              backgroundColor: 'var(--sv-surface)',
              borderBottom: '1px solid var(--sv-card-border)',
            }}
          >
            <div className="flex flex-wrap items-center gap-1.5">
              <FilterChip label="Todos" selected={categoryFilter === 'ALL'} onClick={() => setCategoryFilter('ALL')} />
              {(['MESSAGE', 'SESSION', 'EVENT', 'CROWDFUND', 'TWO_FACTOR'] as ChatCategory[]).map((cat) => (
                <FilterChip
                  key={cat}
                  label={CHAT_CATEGORY_LABELS[cat]}
                  selected={categoryFilter === cat}
                  onClick={() => setCategoryFilter(cat)}
                />
              ))}
            </div>

            <div className="flex items-center gap-2">
              <SquadSearchBar
                value={searchText}
                onChange={setSearchText}
                placeholder="Buscar no chat..."
                className="w-[210px] h-9!"
              />
              <button
                type="button"
                onClick={onOpenDiscordSettings}
                className="inline-flex h-9 shrink-0 items-center gap-1.5 rounded-[11px] px-3 text-[11.5px] font-semibold transition-colors hover:brightness-110"
                style={{
                  backgroundColor: 'var(--sv-bg)',
                  border: '1px solid var(--sv-card-border)',
                }}
              >
                <span
                  className="h-2 w-2 rounded-full"
                  style={{ backgroundColor: discordActive ? '#34D399' : '#F2C94C' }}
                />
                Discord
              </button>
            </div>
          </div>
        )}

        {/* Message Feed */}
        <div
          ref={feedRef}
          className={`flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto ${compactMode ? 'px-3.5 py-3' : 'px-6 py-4'}`}
        >
          {filteredMessages.length === 0 ? (
            <div className="my-auto">
              <EmptyModuleState
                icon={MessageSquare}
                title="Silêncio no canal"
                subtitle="Use ||texto|| para ocultar spoilers e @handle para mencionar alguém do squad."
                ctaLabel="Mandar um Salve"
                onCta={() => actions.sendChatMessage('Salve squad! Bora jogar? 🎮')}
              />
            </div>
          ) : (
            filteredMessages.map((msg) => {
              const mine = msg.senderId === uid;
              const sender = getMemberSnapshot(family, msg.senderId);
              const userColor = sender.avatarColorHex || '#CBA6F7';
              const cat = parseChatCategory(msg.category);
              const cardType = parseChatCardType(msg.cardType);
              const showReactBar = openReactionMsgId === msg.id;
              const existingReactions = Object.entries(msg.reactions ?? {}).filter(([, arr]) => arr.length > 0);

              return (
                <div
                  key={msg.id}
                  className={`flex items-end gap-2.5 ${mine ? 'justify-end' : 'justify-start'}`}
                >
                  {!mine && <PlayerAvatar name={sender.name} colorHex={userColor} size={32} />}

                  <div
                    onClick={() => setOpenReactionMsgId((curr) => (curr === msg.id ? null : msg.id))}
                    className={`flex cursor-pointer flex-col gap-1.5 px-3.5 py-2.5 ${compactMode ? 'max-w-[88%]' : 'max-w-[70%]'}`}
                    style={{
                      borderRadius: mine ? '16px 4px 16px 16px' : '4px 16px 16px 16px',
                      backgroundColor: mine ? hexToRgba(userColor, 0.22) : hexToRgba(userColor, 0.12),
                      border: `1px solid ${hexToRgba(userColor, mine ? 0.58 : 0.36)}`,
                    }}
                  >
                    {(!mine || cat !== 'MESSAGE') && (
                      <div className="flex items-center justify-between gap-2">
                        {!mine && (
                          <span className="text-[11.5px] font-bold" style={{ color: userColor }}>
                            {firstName(sender.name)}
                          </span>
                        )}
                        {cat !== 'MESSAGE' && (
                          <StatusPill text={CHAT_CATEGORY_LABELS[cat]} color={userColor} />
                        )}
                      </div>
                    )}

                    <RichChatText text={msg.text} />

                    {/* Live Interactive Card */}
                    {cardType !== 'NONE' && (
                      <LiveChatCard
                        msg={msg}
                        onOpenPix={(recipientName, pixKey, pixCity, amountCents, description, onConfirmPaid) =>
                          setPixModal({ recipientName, pixKey, pixCity, amountCents, description, onConfirmPaid })
                        }
                      />
                    )}

                    {/* Reactions & Timestamp */}
                    <div className="flex flex-wrap items-center justify-between gap-2 pt-0.5">
                      <div className="flex flex-wrap gap-1">
                        {existingReactions.map(([emoji, users]) => {
                          const iReacted = users.includes(uid);
                          return (
                            <button
                              key={emoji}
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                actions.toggleChatReaction(msg, emoji);
                              }}
                              className="rounded-full px-2 py-0.5 text-[11px] font-semibold"
                              style={{
                                backgroundColor: iReacted ? hexToRgba(userColor, 0.3) : 'var(--sv-bg)',
                                border: `1px solid ${iReacted ? userColor : 'var(--sv-card-border)'}`,
                              }}
                            >
                              {emoji} {users.length}
                            </button>
                          );
                        })}
                      </div>
                      <span className="font-mono-code text-[10px] opacity-70">
                        {mine ? `Você · ${formatHHmm(tsToMillis(msg.createdAt))}` : formatHHmm(tsToMillis(msg.createdAt))}
                      </span>
                    </div>

                    {showReactBar && (
                      <div
                        onClick={(e) => e.stopPropagation()}
                        className="mt-1 flex items-center gap-1 self-start rounded-full px-2 py-1"
                        style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
                      >
                        {QUICK_REACTIONS.map((emoji) => (
                          <button
                            key={emoji}
                            type="button"
                            onClick={() => {
                              actions.toggleChatReaction(msg, emoji);
                              setOpenReactionMsgId(null);
                            }}
                            className="rounded-full px-1.5 py-0.5 text-[15px] transition-transform hover:scale-125"
                          >
                            {emoji}
                          </button>
                        ))}
                      </div>
                    )}
                  </div>
                </div>
              );
            })
          )}
        </div>

        {/* Composer Bar */}
        <div
          className={`flex shrink-0 flex-col gap-1.5 ${compactMode ? 'p-3' : 'px-5 py-3.5'}`}
          style={{
            backgroundColor: 'var(--sv-surface)',
            borderTop: '1px solid var(--sv-card-border)',
          }}
        >
          <div className="flex items-end gap-2">
            <textarea
              ref={inputRef}
              rows={1}
              value={draft}
              maxLength={1000}
              onChange={(e) => setDraft(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.shiftKey) {
                  e.preventDefault();
                  handleSend();
                }
              }}
              placeholder="Mensagem para a Família... (use ||spoiler|| ou @handle)"
              className="max-h-28 min-h-[42px] flex-1 resize-none rounded-[12px] px-3.5 py-2.5 text-[13px] outline-none transition-colors focus:border-[var(--sv-primary)]"
              style={{
                backgroundColor: 'var(--sv-bg)',
                border: '1px solid var(--sv-outline)',
                color: 'var(--sv-on-surface)',
              }}
            />
            <button
              type="button"
              disabled={!draft.trim()}
              onClick={handleSend}
              className="flex h-[42px] w-[42px] shrink-0 items-center justify-center rounded-[12px] transition-opacity disabled:opacity-40"
              style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
              title="Enviar (Enter)"
            >
              <Send className="h-4 w-4" />
            </button>
          </div>
          {!compactMode && (
            <div className="flex items-center justify-between text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
              <span>Enter envia · Shift+Enter quebra linha · Clique em uma mensagem para reagir</span>
              <span className="font-mono-code opacity-75">{draft.length}/1000</span>
            </div>
          )}
        </div>
      </div>

      {/* Desktop Right Squad Members Sidebar (Full Chat Mode Only) */}
      {!compactMode && (
        <aside
          className="hidden w-[256px] shrink-0 flex-col justify-between overflow-y-auto p-4 xl:flex"
          style={{
            backgroundColor: 'var(--sv-surface)',
            borderLeft: '1px solid var(--sv-card-border)',
          }}
        >
          <div className="flex flex-col gap-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-1.5 font-mono-code text-[10.5px] font-bold tracking-wider" style={{ color: 'var(--sv-on-surface-variant)' }}>
                <Users className="h-3.5 w-3.5" />
                SQUAD ({members.length})
              </div>
              <span className="text-[10px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                Clique p/ @
              </span>
            </div>

            <div className="flex flex-col gap-1.5">
              {members.map((m) => {
                const activeSession = state.live.activeSessions.find((s) => s.userId === m.uid);
                return (
                  <button
                    key={m.uid}
                    type="button"
                    onClick={() => insertMention(m.handle || firstName(m.name))}
                    className="flex items-center gap-2.5 rounded-[11px] p-2 text-left transition-colors hover:bg-white/5"
                    style={{
                      backgroundColor: activeSession ? 'rgba(52,211,153,0.08)' : 'var(--sv-bg)',
                      border: `1px solid ${activeSession ? 'rgba(52,211,153,0.35)' : 'var(--sv-card-border)'}`,
                    }}
                  >
                    <PlayerAvatar
                      name={m.name}
                      colorHex={m.avatarColorHex}
                      size={32}
                      showOnlineDot={Boolean(activeSession)}
                    />
                    <div className="min-w-0 flex-1">
                      <div className="truncate text-[12.5px] font-semibold">
                        {firstName(m.name)} {m.uid === uid ? '(Você)' : ''}
                      </div>
                      <div
                        className="truncate text-[10.5px]"
                        style={{ color: activeSession ? 'var(--sv-status-available)' : 'var(--sv-on-surface-variant)' }}
                      >
                        {activeSession ? `🎮 ${activeSession.gameTitle || 'Jogando'}` : m.handle}
                      </div>
                    </div>
                    <AtSign className="h-3.5 w-3.5 shrink-0 opacity-40" />
                  </button>
                );
              })}
            </div>
          </div>

          <div
            className="mt-4 flex flex-col gap-2 rounded-[13px] p-3 text-[11px]"
            style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)', color: 'var(--sv-on-surface-variant)' }}
          >
            <div className="font-bold" style={{ color: 'var(--sv-on-surface)' }}>
              Atalhos do Chat
            </div>
            <div>
              Use <code className="font-mono-code rounded px-1 py-0.5" style={{ backgroundColor: 'var(--sv-surface)' }}>||texto||</code> para ocultar spoilers.
            </div>
            <div>
              Use <code className="font-mono-code rounded px-1 py-0.5" style={{ backgroundColor: 'var(--sv-surface)' }}>@handle</code> para mencionar amigos.
            </div>
            <button
              type="button"
              onClick={onOpenDiscordSettings}
              className="mt-1 flex items-center justify-between rounded-[9px] px-2.5 py-1.5 text-[11px] font-semibold transition-colors hover:brightness-110"
              style={{ backgroundColor: 'var(--sv-surface)', border: '1px solid var(--sv-card-border)', color: 'var(--sv-on-surface)' }}
            >
              <span>Ponte Discord</span>
              <span style={{ color: discordActive ? '#34D399' : '#F2C94C' }}>
                {discordActive ? 'Ativa' : 'Configurar'}
              </span>
            </button>
          </div>
        </aside>
      )}

      {pixModal && <PixQrModal {...pixModal} onDismiss={() => setPixModal(null)} />}
    </div>
  );
};

const LiveChatCard: React.FC<{
  msg: ChatMessage;
  onOpenPix: (
    recipientName: string,
    pixKey: string,
    pixCity: string,
    amountCents: number,
    description: string,
    onConfirmPaid: () => void,
  ) => void;
}> = ({ msg, onOpenPix }) => {
  const { state, actions } = useSquadVault();
  const [inline2Fa, setInline2Fa] = useState('');
  const [copied2Fa, setCopied2Fa] = useState(false);

  const family = state.activeFamily!;
  const uid = state.currentUserId;
  const cardType = parseChatCardType(msg.cardType);

  if (cardType === '2fa_request') {
    const reqId = msg.metadata?.twoFactorRequestId;
    const req = state.live.twoFactorRequests.find((r) => r.id === reqId);
    const requesterId = msg.metadata?.requesterId ?? req?.requesterId;
    const ownerId = msg.metadata?.ownerId ?? req?.ownerId;
    const canSee = uid === requesterId || uid === ownerId;

    if (!canSee) {
      return (
        <div
          onClick={(e) => e.stopPropagation()}
          className="flex items-center gap-2 rounded-[11px] p-2.5 text-[11.5px]"
          style={{ backgroundColor: 'var(--sv-bg)', color: 'var(--sv-on-surface-variant)' }}
        >
          <Lock className="h-3.5 w-3.5 shrink-0" />
          Pedido 2FA privado — visível apenas para solicitante e dono da conta.
        </div>
      );
    }

    const st = req ? parseTwoFactorStatus(req.status) : 'EXPIRED';
    const isExpired = req ? (tsToMillis(req.expiresAt) ?? 0) <= Date.now() : true;
    const acc = state.live.accounts.find((a) => a.id === (msg.metadata?.accountId ?? req?.accountId));

    return (
      <div
        onClick={(e) => e.stopPropagation()}
        className="flex flex-col gap-2 rounded-[12px] p-3"
        style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
      >
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-1.5 text-[12px] font-bold">
            <Shield className="h-3.5 w-3.5" style={{ color: '#FBBF24' }} />
            <span>Código 2FA · {acc?.name ?? 'Conta'}</span>
          </div>
          <StatusPill
            text={isExpired ? 'Expirado' : st === 'SENT' ? 'Código enviado' : 'Aguardando dono'}
            color={isExpired ? '#94A3B8' : st === 'SENT' ? '#34D399' : '#FBBF24'}
          />
        </div>

        {!isExpired && st === 'SENT' && req?.code && (
          <div className="flex items-center justify-between rounded-[9px] px-3 py-2" style={{ backgroundColor: 'var(--sv-success-container)' }}>
            <span className="font-mono-code selectable text-[14.5px] font-bold" style={{ color: 'var(--sv-status-available)' }}>
              Código: {req.code}
            </span>
            <button
              type="button"
              onClick={() => {
                navigator.clipboard.writeText(req.code ?? '');
                setCopied2Fa(true);
                setTimeout(() => setCopied2Fa(false), 2000);
              }}
              className="inline-flex items-center gap-1 text-[11.5px] font-bold"
              style={{ color: 'var(--sv-status-available)' }}
            >
              {copied2Fa ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
              {copied2Fa ? 'Copiado' : 'Copiar'}
            </button>
          </div>
        )}

        {!isExpired && st === 'PENDING' && uid === ownerId && req && (
          <div className="flex items-center gap-1.5">
            <input
              type="text"
              value={inline2Fa}
              maxLength={16}
              onChange={(e) => setInline2Fa(e.target.value.toUpperCase())}
              placeholder="Ex: 849201"
              className="font-mono-code h-9 flex-1 rounded-[9px] px-2.5 text-[12.5px] outline-none"
              style={{ backgroundColor: 'var(--sv-surface)', border: '1px solid var(--sv-outline)', color: 'var(--sv-on-surface)' }}
            />
            <button
              type="button"
              disabled={inline2Fa.trim().length < 4}
              onClick={async () => {
                await actions.sendTwoFactorCode(req.id, inline2Fa.trim());
                setInline2Fa('');
              }}
              className="inline-flex h-9 items-center gap-1 rounded-[9px] px-3 text-[11.5px] font-bold disabled:opacity-45"
              style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
            >
              <Key className="h-3.5 w-3.5" />
              Enviar
            </button>
          </div>
        )}
      </div>
    );
  }

  if (cardType === 'event_card') {
    const ev = state.live.scheduledEvents.find((e) => e.id === msg.metadata?.eventId);
    if (!ev) return null;
    const summary = SchedulingEngine.summarizeRsvps(ev);
    const myRsvp = parseRsvpStatus(ev.rsvps?.[uid]);
    return (
      <div
        onClick={(e) => e.stopPropagation()}
        className="flex flex-col gap-2 rounded-[12px] p-3"
        style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
      >
        <div className="flex items-center gap-1.5 text-[12.5px] font-bold">
          <Calendar className="h-3.5 w-3.5" style={{ color: 'var(--sv-primary)' }} />
          <span className="truncate">{ev.title}</span>
        </div>
        <div className="font-mono-code text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
          às {formatHHmm(tsToMillis(ev.startAt))} · {ev.durationMinutes} min · {summary.goingCount} confirmados ·{' '}
          {summary.maybeCount} talvez
        </div>
        <div className="grid grid-cols-3 gap-1.5">
          {(
            [
              ['GOING', 'Vou', '#34D399'],
              ['MAYBE', 'Talvez', '#FBBF24'],
              ['DECLINED', 'Não vou', '#FB7185'],
            ] as const
          ).map(([rsvp, label, col]) => {
            const active = myRsvp === rsvp;
            return (
              <button
                key={rsvp}
                type="button"
                onClick={() => actions.setEventRsvp(ev, rsvp as RsvpStatus)}
                className="rounded-[8px] py-1.5 text-[11.5px] font-semibold"
                style={{
                  backgroundColor: active ? `${col}26` : 'var(--sv-surface)',
                  border: `1px solid ${active ? col : 'var(--sv-card-border)'}`,
                  color: active ? col : 'var(--sv-on-surface-variant)',
                }}
              >
                {label}
              </button>
            );
          })}
        </div>
      </div>
    );
  }

  if (cardType === 'crowdfund_card') {
    const goal = state.live.crowdfundGoals.find((g) => g.id === msg.metadata?.crowdfundId);
    if (!goal) return null;
    const prog = WishlistEngine.evaluateCrowdfund(goal);
    const isOpen = parseCrowdfundStatus(goal.status) === 'OPEN';
    const buyer = getMemberSnapshot(family, goal.buyerId);
    const myShare = goal.participants.find((p) => p.userId === uid);

    return (
      <div
        onClick={(e) => e.stopPropagation()}
        className="flex flex-col gap-2 rounded-[12px] p-3"
        style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid var(--sv-card-border)' }}
      >
        <div className="flex items-center justify-between gap-2">
          <span className="truncate text-[12.5px] font-bold">Vaquinha · {goal.gameTitle}</span>
          <StatusPill text={isOpen ? `${prog.paidCount}/${prog.totalParticipants}` : 'Concluída'} color={isOpen ? '#FBBF24' : '#34D399'} />
        </div>
        <div className="h-1.5 w-full overflow-hidden rounded-full" style={{ backgroundColor: 'var(--sv-surface)' }}>
          <div className="h-full rounded-full" style={{ width: `${Math.round(prog.progressFraction * 100)}%`, backgroundColor: 'var(--sv-primary)' }} />
        </div>
        <div className="font-mono-code text-[10.5px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
          {formatBrlCents(prog.paidCents)} / {formatBrlCents(prog.totalCents)}
        </div>
        {isOpen && (
          <div className="flex gap-1.5">
            {myShare && !myShare.paid && uid !== goal.buyerId && (
              <button
                type="button"
                onClick={() =>
                  onOpenPix(buyer.name, buyer.pixKey, buyer.pixCity, myShare.shareCents, `Vaquinha: ${goal.gameTitle}`, () =>
                    actions.toggleCrowdfundSharePaid(goal, uid),
                  )
                }
                className="inline-flex h-8 items-center gap-1 rounded-[8px] px-2.5 text-[11px] font-semibold"
                style={{ border: '1px solid var(--sv-outline)' }}
              >
                <QrCode className="h-3 w-3" />
                Pix
              </button>
            )}
            <button
              type="button"
              onClick={() => actions.completeCrowdfundAndMigrate(goal)}
              className="h-8 flex-1 rounded-[8px] text-[11.5px] font-bold"
              style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
            >
              Concluir
            </button>
          </div>
        )}
      </div>
    );
  }

  if (cardType === 'queue_offer') {
    const entry = state.live.queueEntries.find((q) => q.id === msg.metadata?.queueEntryId);
    const acc = state.live.accounts.find((a) => a.id === (msg.metadata?.accountId ?? entry?.accountId));
    const isMyActiveOffer =
      entry &&
      entry.userId === uid &&
      parseQueueStatus(entry.status) === 'OFFERED' &&
      (tsToMillis(entry.offerExpiresAt) ?? 0) > Date.now();

    return (
      <div
        onClick={(e) => e.stopPropagation()}
        className="flex flex-col gap-2 rounded-[12px] p-3"
        style={{ backgroundColor: 'var(--sv-bg)', border: '1px solid rgba(56,189,248,0.45)' }}
      >
        <div className="flex items-center justify-between gap-2">
          <span className="truncate text-[12.5px] font-bold">Oferta de Vaga · {acc?.name ?? 'Conta'}</span>
          <StatusPill text={isMyActiveOffer ? 'Sua vez!' : entry?.status ?? 'Fila'} color="#38BDF8" />
        </div>
        {isMyActiveOffer && acc && (
          <div className="flex gap-1.5">
            <button
              type="button"
              onClick={() => actions.checkInAccount(acc, null, null, 90, false)}
              className="h-8 flex-1 rounded-[8px] text-[11.5px] font-bold"
              style={{ backgroundColor: 'var(--sv-primary)', color: 'var(--sv-on-primary)' }}
            >
              Assumir Vaga
            </button>
            <button
              type="button"
              onClick={() => actions.cancelQueue(entry.id)}
              className="h-8 rounded-[8px] px-2.5 text-[11.5px] font-semibold"
              style={{ border: '1px solid var(--sv-outline)', color: 'var(--sv-status-urgent)' }}
            >
              Recusar
            </button>
          </div>
        )}
      </div>
    );
  }

  return null;
};

export const QuickChatBottomSheet: React.FC<{
  onCreateFamily: () => void;
  onOpenDiscordSettings: () => void;
  onExpandToFullChat: () => void;
  onDismiss: () => void;
}> = ({ onCreateFamily, onOpenDiscordSettings, onExpandToFullChat, onDismiss }) => {
  const { state } = useSquadVault();
  return (
    <SquadBottomSheet
      drawerSide="right"
      onDismiss={onDismiss}
      headerContent={
        <div className="flex items-center justify-between gap-2">
          <div className="flex min-w-0 items-center gap-2.5">
            <div
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-[11px]"
              style={{ backgroundColor: 'var(--sv-primary-container)', color: 'var(--sv-primary)' }}
            >
              <MessageSquare className="h-4 w-4" />
            </div>
            <div className="min-w-0">
              <div className="font-display text-[15px] font-bold">Chat Rápido</div>
              <div className="truncate text-[11px]" style={{ color: 'var(--sv-on-surface-variant)' }}>
                {state.activeFamily?.name ?? 'SquadVault'} · Cards ao vivo
              </div>
            </div>
          </div>
          <button
            type="button"
            onClick={() => {
              onDismiss();
              onExpandToFullChat();
            }}
            title="Expandir para tela cheia"
            className="flex h-8 w-8 items-center justify-center rounded-lg hover:bg-white/10"
            style={{ color: 'var(--sv-primary)' }}
          >
            <Maximize2 className="h-4 w-4" />
          </button>
        </div>
      }
    >
      <div className="flex h-full flex-col">
        <ChatScreen
          compactMode
          onCreateFamily={() => {
            onDismiss();
            onCreateFamily();
          }}
          onOpenDiscordSettings={() => {
            onDismiss();
            onOpenDiscordSettings();
          }}
        />
      </div>
    </SquadBottomSheet>
  );
};
