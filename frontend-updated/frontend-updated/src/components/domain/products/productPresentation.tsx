import type { ReactNode, SyntheticEvent } from "react";
import { Headphones, Mic, Video } from "lucide-react";
import { FALLBACK_BOOK_IMAGE } from "../../../api/client";
import type { ProductAvailability } from "../../../hooks/useOwnershipMap";

export function getMediaTypeMeta(mediaType?: string, size = 12): { label: string; icon: ReactNode } | null {
  switch (mediaType) {
    case "AUDIOBOOK":
      return { label: "Audiobook", icon: <Headphones size={size} /> };
    case "VIDEO_COURSE":
      return { label: "Video Course", icon: <Video size={size} /> };
    case "PODCAST":
      return { label: "Podcast", icon: <Mic size={size} /> };
    default:
      return null;
  }
}

export function getAvailabilityFlags(availability?: ProductAvailability) {
  return {
    canPurchase: availability?.canPurchase !== false,
    canRent: availability?.canRent !== false,
    canBorrow: availability?.canBorrow !== false,
  };
}

export function applyCoverFallback(event: SyntheticEvent<HTMLImageElement>): void {
  event.currentTarget.src = FALLBACK_BOOK_IMAGE;
}
