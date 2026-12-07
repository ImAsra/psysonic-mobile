import { useEffect, useState } from 'react';
import { useLocation, useNavigationType } from 'react-router';
import { MobileSearchOverlay } from '@/features/search';
import { OPEN_SEARCH_EVENT } from '@/lib/dom/openSearch';
import { forgetSearchReturn, takeSearchReturn } from '@/features/mobileShell/utils/searchReturn';

/**
 * The search overlay of the touch shell, in every layout: the tab bar's search tab, the
 * search field of the sidebar layouts and the pages' own search fields all open it through
 * `requestOpenSearch()`.
 */
export default function MobileSearchHost() {
  const { key: locationKey } = useLocation();
  const navigationType = useNavigationType();
  const [searchOpen, setSearchOpen] = useState(false);
  const [searchStart, setSearchStart] = useState<string | undefined>(undefined);

  useEffect(() => {
    const openSearch = (event: Event) => {
      event.preventDefault();
      forgetSearchReturn();
      setSearchStart(undefined);
      setSearchOpen(true);
    };
    window.addEventListener(OPEN_SEARCH_EVENT, openSearch);
    return () => window.removeEventListener(OPEN_SEARCH_EVENT, openSearch);
  }, []);

  // Back from a search result onto the page under the search: the search comes back.
  useEffect(() => {
    const query = takeSearchReturn(locationKey, navigationType === 'POP');
    if (query === null) return;
    // React Compiler set-state-in-effect rule: restoring UI state for a history step.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setSearchStart(query);
    setSearchOpen(true);
  }, [locationKey, navigationType]);

  if (!searchOpen) return null;
  return <MobileSearchOverlay initialQuery={searchStart} onClose={() => setSearchOpen(false)} />;
}
