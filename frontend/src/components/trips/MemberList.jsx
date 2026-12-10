import { UserCheck, Users, Crown, Link2 } from 'lucide-react';
import { Card } from '../common/Card';
import { Button } from '../common/Button';
import { StatusBadge } from '../common/StatusBadge';

export function MemberList({ members = [], onOpenInvite }) {
  return (
    <Card>
      <div className="flex flex-wrap items-center justify-between gap-2 mb-4">
        <div>
          <h2 className="text-lg font-bold text-ink-main flex items-center gap-2">
            <Users className="w-5 h-5 text-primary-dark" aria-hidden="true" />
            참여 중인 친구 ({members.length}명)
          </h2>
          <p className="text-xs text-ink-secondary mt-0.5">
            초대 링크로 회원가입한 친구들이 여행 구성원으로 함께해요
          </p>
        </div>

        {onOpenInvite && (
          <Button size="sm" variant="soft" onClick={onOpenInvite}>
            <Link2 className="w-4 h-4" aria-hidden="true" />
            초대 링크
          </Button>
        )}
      </div>

      {/* 멤버 칩 리스트 */}
      <ul className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
        {members.map((member) => {
          const isOwner = member.role === 'OWNER';

          return (
            <li
              key={member.id}
              className="flex items-center justify-between gap-3 p-3.5 rounded-[16px] bg-surface-bg/75 border border-surface-border"
            >
              <div className="flex items-center gap-3 min-w-0">
                <div
                  className="w-10 h-10 rounded-full flex items-center justify-center font-bold text-sm shrink-0 bg-primary-light text-primary-dark"
                  aria-hidden="true"
                >
                  {member.name?.slice(0, 1) || '?'}
                </div>
                <div className="min-w-0">
                  <div className="flex items-center gap-1.5">
                    <p className="text-sm font-bold text-ink-main truncate">
                      {member.name}
                    </p>
                    {isOwner && (
                      <Crown
                        className="w-3.5 h-3.5 text-[#C98A1A] shrink-0"
                        aria-label="여행 방장"
                      />
                    )}
                  </div>
                  <div className="mt-1">
                    <StatusBadge tone="green">
                      <UserCheck className="w-3 h-3" aria-hidden="true" />
                      {isOwner ? '방장' : '회원'}
                    </StatusBadge>
                  </div>
                </div>
              </div>
            </li>
          );
        })}
      </ul>
    </Card>
  );
}
