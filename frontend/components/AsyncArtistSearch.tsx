'use client';

import * as React from 'react';
import { Check, ChevronsUpDown, Loader2, X } from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import {
  Command,
  CommandEmpty,
  CommandGroup,
  CommandInput,
  CommandItem,
  CommandList,
} from '@/components/ui/command';
import {
  Popover,
  PopoverContent,
  PopoverTrigger,
} from '@/components/ui/popover';
import { searchApi } from '@/lib/api';
import type { ArtistSearchResponse } from '@/types/api';
import { cn } from '@/lib/utils';

export function AsyncArtistSearch({
  selected,
  onChange,
}: {
  selected: string[];
  onChange: (artists: string[]) => void;
}) {
  const [open, setOpen] = React.useState(false);
  const [query, setQuery] = React.useState('');
  const [loading, setLoading] = React.useState(false);
  const [results, setResults] = React.useState<ArtistSearchResponse[]>([]);

  // Debounced search
  React.useEffect(() => {
    if (!query || query.length < 2) {
      setResults([]);
      return;
    }
    const timer = setTimeout(() => {
      setLoading(true);
      searchApi.searchArtists(query)
        .then((data) => setResults(data || []))
        .catch(() => setResults([]))
        .finally(() => setLoading(false));
    }, 400); // 400ms debounce
    return () => clearTimeout(timer);
  }, [query]);

  const handleUnselect = (artistName: string) => {
    onChange(selected.filter((a) => a !== artistName));
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
      <Popover open={open} onOpenChange={setOpen}>
        <PopoverTrigger render={
          <button style={{ width: '100%', display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '10px 14px', borderRadius: 12, border: '1px solid #e4e4e7', background: '#fff', fontSize: 13, color: '#71717a', cursor: 'pointer', outline: 'none' }}>
            <span style={{ fontWeight: 500 }}>Search and add artists on Spotify...</span>
            <ChevronsUpDown style={{ height: 16, width: 16, opacity: 0.5 }} />
          </button>
        } />
        <PopoverContent className="w-[400px] p-0" align="start">
          <Command shouldFilter={false}>
            <CommandInput 
              placeholder="Search Spotify..." 
              value={query} 
              onValueChange={setQuery} 
            />
            <CommandList>
              <CommandEmpty>
                {loading ? (
                  <div className="flex items-center justify-center p-4">
                    <Loader2 className="h-4 w-4 animate-spin text-muted-foreground mr-2" />
                    Searching...
                  </div>
                ) : query.length < 2 ? (
                  'Type at least 2 characters to search'
                ) : (
                  'No artists found.'
                )}
              </CommandEmpty>
              <CommandGroup>
                {!loading && results.map((artist) => (
                  <CommandItem
                    key={artist.id}
                    value={artist.name}
                    onSelect={() => {
                      if (!selected.includes(artist.name)) {
                        onChange([...selected, artist.name]);
                      }
                      setQuery('');
                      setOpen(false);
                    }}
                    className="flex items-center gap-3 cursor-pointer"
                  >
                    {artist.imageUrl ? (
                      <img src={artist.imageUrl} alt={artist.name} className="w-8 h-8 rounded-full object-cover" />
                    ) : (
                      <div className="w-8 h-8 rounded-full bg-muted flex items-center justify-center text-xs text-muted-foreground">
                        No pic
                      </div>
                    )}
                    <span className="flex-1 font-medium">{artist.name}</span>
                    <Check
                      className={cn(
                        "h-4 w-4",
                        selected.includes(artist.name) ? "opacity-100" : "opacity-0"
                      )}
                    />
                  </CommandItem>
                ))}
              </CommandGroup>
            </CommandList>
          </Command>
        </PopoverContent>
      </Popover>

      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
        {selected.map((artistName) => (
          <div key={artistName} style={{ padding: '6px 10px 6px 14px', borderRadius: 999, border: '1px solid #0a0a0a', background: '#0a0a0a', color: '#fff', fontSize: 12, fontWeight: 600, display: 'inline-flex', alignItems: 'center', gap: 6 }}>
            {artistName}
            <button
              type="button"
              onClick={() => handleUnselect(artistName)}
              style={{ background: 'transparent', border: 'none', color: '#fff', padding: 0, display: 'flex', cursor: 'pointer', opacity: 0.7, outline: 'none' }}
              onMouseEnter={e => e.currentTarget.style.opacity='1'} onMouseLeave={e => e.currentTarget.style.opacity='0.7'}
            >
              <X style={{ height: 14, width: 14 }} />
            </button>
          </div>
        ))}
      </div>
    </div>
  );
}
