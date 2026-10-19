package dev.penguteams.claims.api.event;

import dev.penguteams.claims.api.ClaimResult;
import dev.penguteams.claims.api.ClaimedChunk;
import net.minecraft.commands.CommandSourceStack;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Claim lifecycle events, posted on {@code NeoForge.EVENT_BUS}.
 * <p>
 * The {@code Before*} events fire before a claim / unclaim / force-load / unforce-load is applied (also for
 * "check only" requests) and are cancellable: call {@link Before#setProblem(ClaimResult)} (which also cancels)
 * to veto the operation with a reason, or just {@code setCanceled(true)} for a generic failure.
 * The {@code After*} events fire once the change is done.
 */
public abstract class ClaimedChunkEvent extends Event {
    private final CommandSourceStack source;
    private final ClaimedChunk chunk;

    protected ClaimedChunkEvent(CommandSourceStack source, ClaimedChunk chunk) {
        this.source = source;
        this.chunk = chunk;
    }

    public CommandSourceStack getSource() {
        return source;
    }

    /** For {@link BeforeClaim} this is a not-yet-registered chunk object. */
    public ClaimedChunk getChunk() {
        return chunk;
    }

    public abstract static class Before extends ClaimedChunkEvent implements ICancellableEvent {
        @Nullable
        private ClaimResult problem;

        protected Before(CommandSourceStack source, ClaimedChunk chunk) {
            super(source, chunk);
        }

        /** Vetoes the operation with the given (unsuccessful) result and cancels the event. */
        public void setProblem(ClaimResult problem) {
            this.problem = problem;
            setCanceled(true);
        }

        @Nullable
        public ClaimResult getProblem() {
            return problem;
        }

        /** The result the operation should report: the chunk if not cancelled, otherwise the problem. */
        public ClaimResult getResult() {
            if (!isCanceled()) {
                return getChunk();
            }
            return problem != null ? problem : ClaimResult.customProblem("penguteams.claims.claim_result.other");
        }
    }

    public abstract static class After extends ClaimedChunkEvent {
        protected After(CommandSourceStack source, ClaimedChunk chunk) {
            super(source, chunk);
        }
    }

    public static class BeforeClaim extends Before {
        public BeforeClaim(CommandSourceStack source, ClaimedChunk chunk) {
            super(source, chunk);
        }
    }

    public static class BeforeUnclaim extends Before {
        public BeforeUnclaim(CommandSourceStack source, ClaimedChunk chunk) {
            super(source, chunk);
        }
    }

    public static class BeforeLoad extends Before {
        public BeforeLoad(CommandSourceStack source, ClaimedChunk chunk) {
            super(source, chunk);
        }
    }

    public static class BeforeUnload extends Before {
        public BeforeUnload(CommandSourceStack source, ClaimedChunk chunk) {
            super(source, chunk);
        }
    }

    public static class AfterClaim extends After {
        public AfterClaim(CommandSourceStack source, ClaimedChunk chunk) {
            super(source, chunk);
        }
    }

    public static class AfterUnclaim extends After {
        public AfterUnclaim(CommandSourceStack source, ClaimedChunk chunk) {
            super(source, chunk);
        }
    }

    public static class AfterLoad extends After {
        public AfterLoad(CommandSourceStack source, ClaimedChunk chunk) {
            super(source, chunk);
        }
    }

    public static class AfterUnload extends After {
        public AfterUnload(CommandSourceStack source, ClaimedChunk chunk) {
            super(source, chunk);
        }
    }
}
