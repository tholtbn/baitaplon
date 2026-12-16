package com.auction.server.broadcast;

import com.auction.application.event.AuctionCanceledEvent;
import com.auction.application.event.AuctionExtendedEvent;
import com.auction.application.event.AuctionFinishedEvent;
import com.auction.application.event.AuctionStartedEvent;
import com.auction.application.event.BidPlacedEvent;
import com.auction.application.event.DomainEvent;
import com.auction.application.event.EventListener;
import com.auction.application.mapper.DtoMapper;
import com.auction.contract.event.AuctionExtendedPayload;
import com.auction.contract.event.AuctionFinishedPayload;
import com.auction.contract.event.AuctionLifecyclePayload;
import com.auction.contract.event.BidPlacedPayload;
import com.auction.contract.protocol.EventType;
import com.auction.contract.protocol.MessageCodec;
import com.auction.contract.protocol.ServerEvent;
import com.auction.server.network.ClientSession;
import com.auction.server.network.SessionRegistry;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Observer: nghe event nghiệp vụ trên event bus và đẩy {@link ServerEvent} qua socket tới mọi
 * client đang theo dõi phiên đó. Không polling. Mỗi event mã hóa một lần; một client lỗi không làm
 * ảnh hưởng client khác.
 */
public class EventBroadcaster implements EventListener<DomainEvent> {

    private final SessionRegistry registry;
    private final UnaryOperator<String> nameOf;

    /** @param nameOf đổi id người dùng thành tên đăng nhập để client hiển thị */
    public EventBroadcaster(SessionRegistry registry, UnaryOperator<String> nameOf) {
        this.registry = registry;
        this.nameOf = nameOf;
    }

    @Override
    public void on(DomainEvent event) {
        ServerEvent message = toServerEvent(event);
        if (message == null) {
            return;
        }
        Set<ClientSession> subscribers = registry.subscribersOf(event.auctionId());
        if (subscribers.isEmpty()) {
            return;
        }
        String line = MessageCodec.encode(message);
        for (ClientSession session : subscribers) {
            session.sendLine(line); // chỉ xếp hàng đợi: không chờ mạng, không ném exception
        }
    }

    private ServerEvent toServerEvent(DomainEvent event) {
        if (event instanceof BidPlacedEvent e) {
            return ServerEvent.of(
                EventType.BID_PLACED,
                new BidPlacedPayload(
                    e.auctionId(),
                    DtoMapper.toBidDto(e.bid(), nameOf),
                    e.currentPrice(),
                    e.leaderId(),
                    e.endTime(),
                    e.occurredAt()
                )
            );
        } else if (event instanceof AuctionExtendedEvent e) {
            return ServerEvent.of(
                EventType.AUCTION_EXTENDED,
                new AuctionExtendedPayload(
                    e.auctionId(),
                    e.previousEndTime(),
                    e.newEndTime(),
                    e.occurredAt()
                )
            );
        } else if (event instanceof AuctionStartedEvent e) {
            return ServerEvent.of(
                EventType.AUCTION_STARTED,
                new AuctionLifecyclePayload(e.auctionId(), e.occurredAt())
            );
        } else if (event instanceof AuctionFinishedEvent e) {
            return ServerEvent.of(
                EventType.AUCTION_FINISHED,
                new AuctionFinishedPayload(
                    e.auctionId(),
                    e.winnerId(),
                    e.finalPrice(),
                    e.occurredAt(),
                    nameOf.apply(e.winnerId())
                )
            );
        } else if (event instanceof AuctionCanceledEvent e) {
            return ServerEvent.of(
                EventType.AUCTION_CANCELED,
                new AuctionLifecyclePayload(e.auctionId(), e.occurredAt())
            );
        }
        return null;
    }
}
